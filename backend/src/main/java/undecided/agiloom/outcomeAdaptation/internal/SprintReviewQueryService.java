package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoalQuery;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の参照サービス。
 *
 * <p>応答への変換は呼び出し側（トランザクションの外）で行うため、準備内容（デモ対象・未完了項目）と Review議題、
 * Reviewフィードバックの関連・添付資料の遅延読み込みのコレクションをこのトランザクションの中で読み込んでから返す。
 */
@Service
@Transactional(readOnly = true)
class SprintReviewQueryService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewSprintGoalQuery reviewSprintGoalQuery;
  private final ReviewSprintBacklogQuery reviewSprintBacklogQuery;
  private final ReviewFeedbackRepository reviewFeedbackRepository;

  SprintReviewQueryService(
      SprintReviewRepository sprintReviewRepository,
      ReviewSprintGoalQuery reviewSprintGoalQuery,
      ReviewSprintBacklogQuery reviewSprintBacklogQuery,
      ReviewFeedbackRepository reviewFeedbackRepository) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewSprintGoalQuery = reviewSprintGoalQuery;
    this.reviewSprintBacklogQuery = reviewSprintBacklogQuery;
    this.reviewFeedbackRepository = reviewFeedbackRepository;
  }

  public Optional<SprintReview> findById(SnowflakeId id) {
    return sprintReviewRepository.findById(id).map(SprintReviewQueryService::loadCollections);
  }

  /** 対象 Sprint の Sprint Review を返す（UC-SR-001 代替フロー2a、UC-SR-002 4a）。 */
  public Optional<SprintReview> findBySprintId(SnowflakeId sprintId) {
    return sprintReviewRepository
        .findBySprintId(sprintId)
        .map(SprintReviewQueryService::loadCollections);
  }

  /**
   * 対象 Sprint の成果を返す（UC-SR-005 Sprint成果を確認する）。参照だけで、状態の遷移や記録はしない。
   *
   * <p>Sprint Goal と Sprint Backlog は、状態を検証した後に照会ポートから取得する。
   *
   * @param sprintId Sprint の ID
   * @return 成果。Sprint Review が開始されていない場合は空
   * @throws IllegalStateException Sprint Review が準備されていない場合（前置条件 UC-SR-002 完了）
   */
  public Optional<SprintOutcome> findOutcomeBySprintId(SnowflakeId sprintId) {
    return sprintReviewRepository
        .findBySprintId(sprintId)
        .map(
            review -> {
              review.requireOutcomeConfirmable();
              return new SprintOutcome(
                  loadCollections(review),
                  reviewSprintGoalQuery.findBySprintId(sprintId).orElse(null),
                  reviewSprintBacklogQuery.findBySprintId(sprintId));
            });
  }

  /**
   * 記録したフィードバックを返す（UC-SR-007 基本フロー9）。関連と添付資料の遅延読み込みのコレクションをこのトランザクションの中で
   * 読み込んでから返す。
   *
   * @param id フィードバックの ID
   * @return フィードバック。存在しない場合は空
   */
  public Optional<ReviewFeedback> findFeedbackById(SnowflakeId id) {
    return reviewFeedbackRepository
        .findById(id)
        .map(SprintReviewQueryService::loadFeedbackCollections);
  }

  /**
   * 分類したフィードバックを指定した順で返す（UC-SR-008 基本フロー7・8）。関連と添付資料の遅延読み込みのコレクションを
   * このトランザクションの中で読み込んでから返す。
   *
   * @param ids フィードバックの ID
   * @return フィードバック（指定した順）
   * @throws EntityNotFoundException 存在しないフィードバックがある場合
   */
  public List<ReviewFeedback> findFeedbacksByIds(List<SnowflakeId> ids) {
    return ids.stream()
        .map(
            id ->
                findFeedbackById(id)
                    .orElseThrow(
                        () -> new EntityNotFoundException("Review feedback not found: " + id.value())))
        .toList();
  }

  /**
   * 対象 Sprint の Sprint Review の未分類のフィードバックを、記録日時の順で返す（UC-SR-008 基本フロー2・4）。関連と添付資料の
   * 遅延読み込みのコレクションをこのトランザクションの中で読み込んでから返す。
   *
   * @param sprintId Sprint の ID
   * @return 未分類のフィードバック。Sprint Review が開始されていない場合は空
   */
  public Optional<List<ReviewFeedback>> findUnclassifiedFeedbacksBySprintId(SnowflakeId sprintId) {
    return sprintReviewRepository
        .findBySprintId(sprintId)
        .map(
            review ->
                reviewFeedbackRepository
                    .findBySprintReviewIdAndCategoryIsNullOrderByRecordedAtAscIdAsc(review.getId())
                    .stream()
                    .map(SprintReviewQueryService::loadFeedbackCollections)
                    .toList());
  }

  /** Reviewフィードバックの遅延読み込みのコレクション（関連・添付資料）を初期化する。 */
  private static ReviewFeedback loadFeedbackCollections(ReviewFeedback feedback) {
    feedback.getRelatedItems();
    feedback.getAttachments();
    return feedback;
  }

  /**
   * 遅延読み込みのコレクション（デモ対象・未完了項目・Review議題）を初期化する。複数の List を 1 回のフェッチで読み込むと
   * Hibernate が複数の bag の同時フェッチを拒否するため、コレクションごとに読み込む。
   */
  private static SprintReview loadCollections(SprintReview review) {
    review.getDemoTargets().size();
    review.getIncompleteItems().size();
    review.getAgendaItems().size();
    return review;
  }
}
