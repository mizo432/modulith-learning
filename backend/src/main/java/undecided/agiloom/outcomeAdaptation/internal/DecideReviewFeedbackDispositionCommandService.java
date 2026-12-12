package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionDecided;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * フィードバック対応方針決定コマンドサービス（UC-SR-009）。
 *
 * <p>記録済みの Reviewフィードバック（INF-SR-05）に対応方針（INF-SR-06）を決定し、EVT-SR-009
 * （{@link ReviewFeedbackDispositionDecided}）を発行する。決定できるのは対象 Sprint のチームの PO（ACT-02）だけ（制約3）。
 * 対応方針はフィードバックごとに 1 件で、決定済みなら同じ対応方針を決め直す（設計判断D2）。ADD_BACKLOG を選んでも、
 * バックログなど他のモジュールには書き込まない（制約1 自動登録禁止）。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ フィードバックの存在と所属（404）→ 入力の検証
 * （400）。権限のない操作者にフィードバックの有無を明かさない。UC-SR-009 の前置条件は Sprint Review の状態も分類の完了も求めない
 * ため、どちらも確認しない（設計判断D7・D8）。
 */
@Service
@Transactional
class DecideReviewFeedbackDispositionCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewFeedbackRepository reviewFeedbackRepository;
  private final ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  DecideReviewFeedbackDispositionCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewFeedbackRepository reviewFeedbackRepository,
      ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewFeedbackRepository = reviewFeedbackRepository;
    this.reviewFeedbackDispositionRepository = reviewFeedbackDispositionRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * フィードバックの対応方針を決定する。決定済みなら決め直す。
   *
   * @param command 決定内容
   * @return 対応方針の ID（決め直したときは既存の ID）
   * @throws EntityNotFoundException Sprint Review が開始されていない、対象 Sprint が存在しない、またはフィードバックが存在しないか
   *     対象の Sprint Review に属さない場合
   * @throws SprintReviewPermissionDeniedException 操作者がチームの PO でない場合
   * @throws IllegalArgumentException 判断理由が空白、または対応方針と確認項目が矛盾する場合
   * @throws IllegalStateException 同じフィードバックへの同時の初回決定で、別の要求が先に決定した場合
   */
  public SnowflakeId execute(DecideReviewFeedbackDispositionCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    SprintReviewCommandSupport.requireProductOwner(
        scrumTeamRoleCheck, target.scrumTeamId(), actorEmployeeId, "decide feedback disposition");
    ReviewFeedback feedback = requireFeedbackOf(review, command.feedbackId());

    LocalDateTime now = LocalDateTime.now(clock);
    Optional<ReviewFeedbackDisposition> existing =
        reviewFeedbackDispositionRepository.findByFeedbackId(feedback.getId());
    ReviewFeedbackDisposition disposition;
    if (existing.isPresent()) {
      disposition = existing.get();
      disposition.redecide(
          command.disposition(),
          command.reason(),
          command.confirmationTarget(),
          command.confirmationItems(),
          actorEmployeeId,
          now);
    } else {
      disposition =
          ReviewFeedbackDisposition.decide(
              snowflakeIdGenerator.nextIdValue(),
              feedback.getId(),
              command.disposition(),
              command.reason(),
              command.confirmationTarget(),
              command.confirmationItems(),
              actorEmployeeId,
              now);
    }
    ReviewFeedbackDisposition saved = saveDetectingConcurrentDecision(disposition);

    eventPublisher.publishEvent(
        new ReviewFeedbackDispositionDecided(
            saved.getId(),
            saved.getFeedbackId(),
            review.getId(),
            review.getSprintId(),
            saved.getDisposition(),
            saved.getReason(),
            actorEmployeeId,
            now));
    return saved.getId();
  }

  /**
   * 対応方針のフィードバックを返す。
   *
   * @throws EntityNotFoundException フィードバックが存在しない、または対象の Sprint Review に属さない場合
   */
  private ReviewFeedback requireFeedbackOf(SprintReview review, SnowflakeId feedbackId) {
    return reviewFeedbackRepository
        .findById(feedbackId)
        // 別の Sprint Review のフィードバックは、存在を明かさず見つからないものとして扱う
        .filter(feedback -> Objects.equals(feedback.getSprintReviewId(), review.getId()))
        .orElseThrow(
            () ->
                new EntityNotFoundException(
                    "Review feedback not found in the Sprint Review: " + feedbackId.value()));
  }

  /**
   * 対応方針を保存し、その場で DB に反映する。同じフィードバックへの同時の初回決定は一意制約
   * （uk_sprint_review_feedback_dispositions_feedback）の違反として flush のときに検出し、状態の不整合（409）に変換する
   * （設計判断D9）。DB のメッセージは応答に含めない。
   */
  private ReviewFeedbackDisposition saveDetectingConcurrentDecision(
      ReviewFeedbackDisposition disposition) {
    try {
      return reviewFeedbackDispositionRepository.saveAndFlush(disposition);
    } catch (DataIntegrityViolationException e) {
      throw new IllegalStateException(
          "Review feedback disposition was decided by another request: feedback "
              + disposition.getFeedbackId().value(),
          e);
    }
  }
}
