package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryUpdated;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 既存Story更新コマンドサービス（UC-SR-011）。
 *
 * <p>対応方針が MODIFY_STORY のフィードバック（前置条件2）に基づき、既存の Epic・Feature・Story への変更内容を項目ごとに記録し、
 * 項目ごとに EVT-SR-011（{@link ExistingStoryUpdated}）を発行する。変更できるのは対象 Sprint のチームの PO（ACT-02）だけ
 * （制約3）。対象項目の実体を持つ requirementBacklog などのモジュールには書き込まず、変更記録を outcomeAdaptation の中に
 * 変更履歴として保存する（制約2、設計判断R1・R2）。フィードバックとその対応方針は変更しない。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ フィードバックの存在と所属（404）→ 対応方針
 * （409）→ 入力の検証（400）。権限のない操作者にフィードバックの有無や状態を明かさない。複数の項目は同じトランザクションで記録し、
 * 1 件でも検証に失敗したら何も記録しない（代替フロー3a）。
 */
@Service
@Transactional
class UpdateExistingStoriesCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewFeedbackRepository reviewFeedbackRepository;
  private final ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  private final ExistingStoryChangeRepository existingStoryChangeRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateExistingStoriesCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewFeedbackRepository reviewFeedbackRepository,
      ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository,
      ExistingStoryChangeRepository existingStoryChangeRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewFeedbackRepository = reviewFeedbackRepository;
    this.reviewFeedbackDispositionRepository = reviewFeedbackDispositionRepository;
    this.existingStoryChangeRepository = existingStoryChangeRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * フィードバックに基づいて、既存の Epic・Feature・Story への変更を記録する。
   *
   * @param command 変更内容
   * @return 記録した変更の ID（指定した変更の順）
   * @throws EntityNotFoundException Sprint Review が開始されていない、対象 Sprint が存在しない、またはフィードバックが存在しないか
   *     対象の Sprint Review に属さない場合
   * @throws SprintReviewPermissionDeniedException 操作者がチームの PO でない場合
   * @throws IllegalStateException フィードバックの対応方針が未決定、または MODIFY_STORY でない場合
   * @throws IllegalArgumentException 変更が 1 件もない、同じ種別と ID の項目が重複している、または変更内容が空白の場合
   */
  public List<SnowflakeId> execute(UpdateExistingStoriesCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    SprintReviewCommandSupport.requireProductOwner(
        scrumTeamRoleCheck, target.scrumTeamId(), actorEmployeeId, "update existing stories");
    ReviewFeedback feedback =
        SprintReviewCommandSupport.requireFeedbackOf(
            reviewFeedbackRepository, review, command.feedbackId());
    requireModifyStoryDisposition(feedback);
    requireDistinctItems(command.changes());

    LocalDateTime now = LocalDateTime.now(clock);
    // 全項目の検証（変更内容の必須）を保存より前に終え、1 件でも不正なら何も保存しない
    List<ExistingStoryChange> changes =
        command.changes().stream()
            .map(
                change ->
                    ExistingStoryChange.record(
                        snowflakeIdGenerator.nextIdValue(),
                        feedback.getId(),
                        change.item(),
                        change.changeContent(),
                        actorEmployeeId,
                        now))
            .toList();
    List<ExistingStoryChange> saved = existingStoryChangeRepository.saveAll(changes);

    for (ExistingStoryChange change : saved) {
      eventPublisher.publishEvent(
          new ExistingStoryUpdated(
              change.getId(),
              change.getFeedbackId(),
              review.getId(),
              review.getSprintId(),
              change.getItem().itemType(),
              change.getItem().itemId(),
              change.getChangeContent(),
              change.getChangedBy(),
              change.getChangedAt()));
    }
    return saved.stream().map(ExistingStoryChange::getId).toList();
  }

  /**
   * フィードバックの対応方針が MODIFY_STORY であることを検査する（前置条件2）。
   *
   * @throws IllegalStateException 対応方針が未決定、または MODIFY_STORY でない場合
   */
  private void requireModifyStoryDisposition(ReviewFeedback feedback) {
    ReviewFeedbackDispositionType disposition =
        reviewFeedbackDispositionRepository
            .findByFeedbackId(feedback.getId())
            .map(ReviewFeedbackDisposition::getDisposition)
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Review feedback disposition is not decided: feedback "
                            + feedback.getId().value()));
    if (disposition != ReviewFeedbackDispositionType.MODIFY_STORY) {
      throw new IllegalStateException(
          "Existing stories can be updated only from feedback decided as MODIFY_STORY: feedback "
              + feedback.getId().value()
              + " is "
              + disposition);
    }
  }

  /**
   * 変更が 1 件以上あり、同じ種別と ID の項目が重複していないことを検査する（代替フロー3a）。
   *
   * @throws IllegalArgumentException 変更が 1 件もない、または同じ種別と ID の項目が重複している場合
   */
  private static void requireDistinctItems(List<UpdateExistingStoriesCommand.Change> changes) {
    if (changes.isEmpty()) {
      throw new IllegalArgumentException("At least one change is required");
    }
    Set<ReviewFeedbackRelatedItem> items = new HashSet<>();
    for (UpdateExistingStoriesCommand.Change change : changes) {
      ReviewFeedbackRelatedItem item = change.item();
      if (!items.add(item)) {
        throw new IllegalArgumentException(
            "Duplicate item: " + item.itemType() + " " + item.itemId().value());
      }
    }
  }
}
