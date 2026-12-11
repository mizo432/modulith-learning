package undecided.agiloom.outcomeAdaptation.internal;

import static undecided.agiloom.outcomeAdaptation.internal.SprintReviewResponse.idString;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.internal.SprintReviewResponse.DemoTargetResponse;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoal;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint の成果のレスポンス（UC-SR-005 Sprint成果を確認する）。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param status Sprint Review の状態（コード値）
 * @param sprintGoal Sprint Goal（未設定なら null、基本フロー2）
 * @param achievement 達成状況（計画と実際の比較、基本フロー2・制約3）
 * @param completedStories 完了 Story（基本フロー3）
 * @param incompleteStories 未完了 Story とその理由（基本フロー3・代替フロー3a）
 * @param increments 完成したインクリメント（基本フロー4・制約1）
 * @param hasIncrement 完成したインクリメントがあれば true（なければ false で、代替フロー4a の通知に使う）
 */
record SprintOutcomeResponse(
    String sprintReviewId,
    String sprintId,
    SprintReviewStatus status,
    @Nullable String sprintGoal,
    AchievementResponse achievement,
    List<CompletedStoryResponse> completedStories,
    List<IncompleteStoryResponse> incompleteStories,
    List<DemoTargetResponse> increments,
    boolean hasIncrement) {

  static SprintOutcomeResponse from(SprintOutcome outcome) {
    List<ReviewSprintBacklogItem> completed = outcome.completedItems();
    List<ReviewSprintBacklogItem> incomplete = outcome.incompleteItems();
    Map<SnowflakeId, String> reasons = outcome.incompleteReasons();
    List<DemoTargetResponse> increments =
        outcome.increments().stream().map(DemoTargetResponse::from).toList();
    ReviewSprintGoal goal = outcome.sprintGoal();
    return new SprintOutcomeResponse(
        idString(outcome.review().getId()),
        idString(outcome.review().getSprintId()),
        outcome.review().getStatus(),
        goal == null ? null : goal.goalDescription(),
        new AchievementResponse(
            outcome.backlogItems().size(), completed.size(), incomplete.size()),
        completed.stream()
            .map(item -> new CompletedStoryResponse(idString(item.sprintBacklogItemId())))
            .toList(),
        incomplete.stream()
            .map(
                item ->
                    new IncompleteStoryResponse(
                        idString(item.sprintBacklogItemId()),
                        reasons.get(item.sprintBacklogItemId())))
            .toList(),
        increments,
        !increments.isEmpty());
  }

  /**
   * 達成状況。計画（Sprint Backlog の全項目）と実際の結果（完了・未完了の件数）を比較できるようにする。
   *
   * @param plannedCount 計画した Sprint Backlog 項目の件数
   * @param completedCount 完了した項目の件数
   * @param incompleteCount 完了していない項目の件数
   */
  record AchievementResponse(int plannedCount, int completedCount, int incompleteCount) {}

  /**
   * 完了 Story。
   *
   * @param sprintBacklogItemId Sprint Backlog 項目の ID
   */
  record CompletedStoryResponse(String sprintBacklogItemId) {}

  /**
   * 未完了 Story とその理由。
   *
   * @param sprintBacklogItemId Sprint Backlog 項目の ID
   * @param reason 準備時に記録した未完了の理由（記録がなければ null）
   */
  record IncompleteStoryResponse(String sprintBacklogItemId, @Nullable String reason) {}
}
