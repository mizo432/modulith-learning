package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoalQuery;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の参照サービス。
 *
 * <p>応答への変換は呼び出し側（トランザクションの外）で行うため、準備内容（デモ対象・未完了項目）と Review議題、
 * Reviewフィードバックの関連・添付資料、Review決定事項の継続確認事項の遅延読み込みのコレクションをこのトランザクションの中で
 * 読み込んでから返す。
 */
@Service
@Transactional(readOnly = true)
class SprintReviewQueryService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewSprintGoalQuery reviewSprintGoalQuery;
  private final ReviewSprintBacklogQuery reviewSprintBacklogQuery;
  private final ReviewFeedbackRepository reviewFeedbackRepository;
  private final ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  private final ExistingStoryChangeRepository existingStoryChangeRepository;
  private final BacklogCandidateRepository backlogCandidateRepository;
  private final ReviewDecisionRepository reviewDecisionRepository;

  SprintReviewQueryService(
      SprintReviewRepository sprintReviewRepository,
      ReviewSprintGoalQuery reviewSprintGoalQuery,
      ReviewSprintBacklogQuery reviewSprintBacklogQuery,
      ReviewFeedbackRepository reviewFeedbackRepository,
      ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository,
      ExistingStoryChangeRepository existingStoryChangeRepository,
      BacklogCandidateRepository backlogCandidateRepository,
      ReviewDecisionRepository reviewDecisionRepository) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewSprintGoalQuery = reviewSprintGoalQuery;
    this.reviewSprintBacklogQuery = reviewSprintBacklogQuery;
    this.reviewFeedbackRepository = reviewFeedbackRepository;
    this.reviewFeedbackDispositionRepository = reviewFeedbackDispositionRepository;
    this.existingStoryChangeRepository = existingStoryChangeRepository;
    this.backlogCandidateRepository = backlogCandidateRepository;
    this.reviewDecisionRepository = reviewDecisionRepository;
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
              return toOutcome(review);
            });
  }

  /**
   * 対象 Sprint の完了した Sprint Review の結果を返す（UC-SR-014 Sprint Review結果を確認する）。参照だけで、状態の遷移や記録はしない。
   *
   * <p>成果と各記録は、状態を検証した後に取得する。フィードバックに紐づく対応方針・バックログ候補・変更記録は、この Review の
   * フィードバック ID で取得する。
   *
   * @param sprintId Sprint の ID
   * @return 結果。Sprint Review が開始されていない場合は空
   * @throws IllegalStateException Sprint Review が完了していない場合（前置条件「Sprint Reviewが完了していること」）
   */
  public Optional<SprintReviewResult> findResultBySprintId(SnowflakeId sprintId) {
    return sprintReviewRepository
        .findBySprintId(sprintId)
        .map(
            review -> {
              review.requireResultConfirmable();
              return toResult(review);
            });
  }

  /**
   * 指定した Sprint の Sprint Review の結果を、指定した順で返す（UC-SR-014 代替フロー2a 複数の Sprint Review の比較）。
   * 指定した順に照会し、最初に失敗した Sprint の例外で全体を失敗にする（一部の結果だけを返さない）。
   *
   * @param sprintIds Sprint の ID
   * @return 結果（指定した順）
   * @throws EntityNotFoundException Sprint Review が開始されていない Sprint がある場合
   * @throws IllegalStateException Sprint Review が完了していない Sprint がある場合
   */
  public List<SprintReviewResult> findResultsBySprintIds(List<SnowflakeId> sprintIds) {
    return sprintIds.stream()
        .map(
            sprintId ->
                findResultBySprintId(sprintId)
                    .orElseThrow(
                        () ->
                            new EntityNotFoundException(
                                "Sprint Review not found for sprint: " + sprintId.value())))
        .toList();
  }

  /** 完了した Sprint Review の結果を、成果と、フィードバック・対応方針・バックログ候補・変更記録・決定事項とともに組み立てる。 */
  private SprintReviewResult toResult(SprintReview review) {
    SprintOutcome outcome = toOutcome(review);
    List<ReviewFeedback> feedbacks =
        reviewFeedbackRepository
            .findBySprintReviewIdOrderByRecordedAtAscIdAsc(review.getId())
            .stream()
            .map(SprintReviewQueryService::loadFeedbackCollections)
            .toList();
    List<SnowflakeId> feedbackIds = feedbacks.stream().map(ReviewFeedback::getId).toList();
    Map<SnowflakeId, ReviewFeedbackDisposition> dispositionsByFeedbackId =
        reviewFeedbackDispositionRepository.findByFeedbackIdIn(feedbackIds).stream()
            .collect(
                Collectors.toMap(ReviewFeedbackDisposition::getFeedbackId, Function.identity()));
    return new SprintReviewResult(
        outcome,
        feedbacks,
        dispositionsByFeedbackId,
        backlogCandidateRepository.findByFeedbackIdInOrderByCreatedAtAscIdAsc(feedbackIds),
        reviewDecisionRepository
            .findBySprintReviewIdOrderByRecordedAtAscIdAsc(review.getId())
            .stream()
            .map(SprintReviewQueryService::loadDecisionCollections)
            .toList(),
        existingStoryChangeRepository.findByFeedbackIdInOrderByChangedAtAscIdAsc(feedbackIds));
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

  /**
   * 対象 Sprint の Sprint Review の未評価（対応方針が未決定）のフィードバックを、記録日時の順で返す（UC-SR-009 基本フロー2）。
   * 追加情報を確認（NEED_INFO）の保留状態も、対応方針が決定済みのため含めない。関連と添付資料の遅延読み込みのコレクションを
   * このトランザクションの中で読み込んでから返す。
   *
   * <p>フィードバックの ID（{@code @Id}）と対応方針のフィードバック ID を SQL で突き合わせず、決定済みのフィードバック ID を
   * 取得して除外する。{@code @Id} の SnowflakeId には変換器が適用されず、Hibernate が生成するスキーマ（テストの create-drop）では
   * 両者の列の型が一致しないためである。
   *
   * @param sprintId Sprint の ID
   * @return 未評価のフィードバック。Sprint Review が開始されていない場合は空
   */
  public Optional<List<ReviewFeedback>> findUndecidedFeedbacksBySprintId(SnowflakeId sprintId) {
    return sprintReviewRepository
        .findBySprintId(sprintId)
        .map(
            review -> {
              List<ReviewFeedback> feedbacks =
                  reviewFeedbackRepository.findBySprintReviewIdOrderByRecordedAtAscIdAsc(
                      review.getId());
              Set<SnowflakeId> decided =
                  reviewFeedbackDispositionRepository
                      .findByFeedbackIdIn(feedbacks.stream().map(ReviewFeedback::getId).toList())
                      .stream()
                      .map(ReviewFeedbackDisposition::getFeedbackId)
                      .collect(Collectors.toSet());
              return feedbacks.stream()
                  .filter(feedback -> !decided.contains(feedback.getId()))
                  .map(SprintReviewQueryService::loadFeedbackCollections)
                  .toList();
            });
  }

  /**
   * 決定したフィードバック対応方針を返す（UC-SR-009 基本フロー9・10）。
   *
   * @param id 対応方針の ID
   * @return 対応方針。存在しない場合は空
   */
  public Optional<ReviewFeedbackDisposition> findDispositionById(SnowflakeId id) {
    return reviewFeedbackDispositionRepository.findById(id);
  }

  /**
   * 記録した既存の Epic・Feature・Story の変更を、指定した順で返す（UC-SR-011 基本フロー8・9）。
   *
   * @param ids 変更記録の ID
   * @return 変更記録（指定した順）
   * @throws EntityNotFoundException 存在しない変更記録がある場合
   */
  public List<ExistingStoryChange> findStoryChangesByIds(List<SnowflakeId> ids) {
    return ids.stream()
        .map(
            id ->
                existingStoryChangeRepository
                    .findById(id)
                    .orElseThrow(
                        () ->
                            new EntityNotFoundException(
                                "Existing story change not found: " + id.value())))
        .toList();
  }

  /**
   * 作成したバックログ候補を返す（UC-SR-010 基本フロー9・10）。
   *
   * @param id バックログ候補の ID
   * @return バックログ候補。存在しない場合は空
   */
  public Optional<BacklogCandidate> findBacklogCandidateById(SnowflakeId id) {
    return backlogCandidateRepository.findById(id);
  }

  /**
   * 記録した決定事項を返す（UC-SR-012 基本フロー7）。継続確認事項の遅延読み込みのコレクションをこのトランザクションの中で
   * 読み込んでから返す。
   *
   * @param id 決定事項の ID
   * @return 決定事項。存在しない場合は空
   */
  public Optional<ReviewDecision> findDecisionById(SnowflakeId id) {
    return reviewDecisionRepository
        .findById(id)
        .map(SprintReviewQueryService::loadDecisionCollections);
  }

  /** Review決定事項の遅延読み込みのコレクション（継続確認事項）を初期化する。 */
  private static ReviewDecision loadDecisionCollections(ReviewDecision decision) {
    decision.getActions();
    return decision;
  }

  /** Sprint Review の成果を、照会ポートから取得した Sprint Goal と Sprint Backlog とともに組み立てる。 */
  private SprintOutcome toOutcome(SprintReview review) {
    SnowflakeId sprintId = review.getSprintId();
    return new SprintOutcome(
        loadCollections(review),
        reviewSprintGoalQuery.findBySprintId(sprintId).orElse(null),
        reviewSprintBacklogQuery.findBySprintId(sprintId));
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
