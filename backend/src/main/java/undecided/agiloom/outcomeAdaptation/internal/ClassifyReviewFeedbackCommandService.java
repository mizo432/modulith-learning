package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackClassified;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック分類コマンドサービス（UC-SR-008）。
 *
 * <p>記録済みの Reviewフィードバック（INF-SR-05）に分類を設定し、分類したフィードバックごとに EVT-SR-008
 * （{@link ReviewFeedbackClassified}）を発行する。分類できるのは対象 Sprint のチームの PO（ACT-02）だけ（制約2）。1 件の分類
 * （基本フロー）と一括分類（代替フロー2a）は同じ規則で扱い、1 件でも対象にできないフィードバックがあれば、どれも分類しない。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 入力の照合（400）→ フィードバックの存在と
 * 所属（404）。権限のない操作者にフィードバックの有無を明かさない。UC-SR-008 の前置条件は Sprint Review の状態を求めないため、
 * 状態は確認しない。
 */
@Service
@Transactional
class ClassifyReviewFeedbackCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewFeedbackRepository reviewFeedbackRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  ClassifyReviewFeedbackCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewFeedbackRepository reviewFeedbackRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewFeedbackRepository = reviewFeedbackRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * フィードバックを分類する。
   *
   * @param command 分類内容
   * @return 分類したフィードバックの ID（指定した順）
   * @throws EntityNotFoundException Sprint Review が開始されていない、対象 Sprint が存在しない、またはフィードバックが存在しないか
   *     対象の Sprint Review に属さない場合
   * @throws SprintReviewPermissionDeniedException 操作者がチームの PO でない場合
   * @throws IllegalArgumentException フィードバックを 1 件も指定していない、または同じフィードバックを重複して指定した場合
   */
  public List<SnowflakeId> execute(ClassifyReviewFeedbackCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    SprintReviewCommandSupport.requireProductOwner(
        scrumTeamRoleCheck, target.scrumTeamId(), actorEmployeeId, "classify feedback");
    requireDistinctFeedbackIds(command.feedbackIds());

    // 全件の存在と所属を確かめてから分類し、一部だけが分類された状態を作らない
    List<ReviewFeedback> feedbacks = requireFeedbacksOf(review, command.feedbackIds());

    LocalDateTime now = LocalDateTime.now(clock);
    for (ReviewFeedback feedback : feedbacks) {
      feedback.classify(command.category(), now);
    }
    reviewFeedbackRepository.saveAll(feedbacks);

    for (ReviewFeedback feedback : feedbacks) {
      eventPublisher.publishEvent(
          new ReviewFeedbackClassified(
              feedback.getId(),
              review.getId(),
              review.getSprintId(),
              command.category(),
              actorEmployeeId,
              now));
    }
    return command.feedbackIds();
  }

  private static void requireDistinctFeedbackIds(List<SnowflakeId> feedbackIds) {
    if (feedbackIds.isEmpty()) {
      throw new IllegalArgumentException("At least one feedback must be specified");
    }
    Set<SnowflakeId> seen = new HashSet<>();
    for (SnowflakeId feedbackId : feedbackIds) {
      if (!seen.add(feedbackId)) {
        throw new IllegalArgumentException("Duplicate feedback: " + feedbackId.value());
      }
    }
  }

  /**
   * 指定したフィードバックを指定した順で返す。
   *
   * @throws EntityNotFoundException 1 件でも存在しない、または対象の Sprint Review に属さない場合
   */
  private List<ReviewFeedback> requireFeedbacksOf(
      SprintReview review, List<SnowflakeId> feedbackIds) {
    Map<SnowflakeId, ReviewFeedback> found = new HashMap<>();
    for (ReviewFeedback feedback : reviewFeedbackRepository.findAllById(feedbackIds)) {
      found.put(feedback.getId(), feedback);
    }
    return feedbackIds.stream()
        .map(
            feedbackId -> {
              ReviewFeedback feedback = found.get(feedbackId);
              // 別の Sprint Review のフィードバックは、存在を明かさず見つからないものとして扱う
              if (feedback == null
                  || !Objects.equals(feedback.getSprintReviewId(), review.getId())) {
                throw new EntityNotFoundException(
                    "Review feedback not found in the Sprint Review: " + feedbackId.value());
              }
              return feedback;
            })
        .toList();
  }
}
