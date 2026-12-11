package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoal;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint の成果（UC-SR-005 Sprint成果を確認する）の照会結果。
 *
 * <p>完了・未完了は照会時点の Sprint Backlog の完了（Definition of Done を満たしているか）で判定する。
 * 未完了の項目を完了 Story・完成したインクリメントに含めない（制約1・2）。
 *
 * @param review 準備済みの Sprint Review（準備内容を読み込み済み）
 * @param sprintGoal 対象 Sprint の Sprint Goal（未設定なら null）
 * @param backlogItems 対象 Sprint の Sprint Backlog 項目（計画）
 */
record SprintOutcome(
    SprintReview review,
    @Nullable ReviewSprintGoal sprintGoal,
    List<ReviewSprintBacklogItem> backlogItems) {

  /** 完了 Story（完了の Sprint Backlog 項目、基本フロー3）。 */
  List<ReviewSprintBacklogItem> completedItems() {
    return backlogItems.stream().filter(ReviewSprintBacklogItem::done).toList();
  }

  /** 未完了 Story（完了でない Sprint Backlog 項目、基本フロー3・制約2）。 */
  List<ReviewSprintBacklogItem> incompleteItems() {
    return backlogItems.stream().filter(item -> !item.done()).toList();
  }

  /**
   * 未完了 Story の理由（代替フロー3a）。準備時（UC-SR-002）に記録した理由を Sprint Backlog 項目の ID で引けるようにする。
   * 理由を記録していない項目は含まない（項目ごとの一意制約により ID は重複しない）。
   */
  Map<SnowflakeId, String> incompleteReasons() {
    return review.getIncompleteItems().stream()
        .collect(
            Collectors.toMap(
                SprintReviewIncompleteItem::getSprintBacklogItemId,
                SprintReviewIncompleteItem::getReason));
  }

  /** 完成したインクリメント（デモ対象のうち、Sprint Backlog 項目が現在も完了のもの。基本フロー4・制約1）。 */
  List<SprintReviewDemoTarget> increments() {
    Set<SnowflakeId> doneIds =
        completedItems().stream()
            .map(ReviewSprintBacklogItem::sprintBacklogItemId)
            .collect(Collectors.toSet());
    return review.getDemoTargets().stream()
        .filter(target -> doneIds.contains(target.getSprintBacklogItemId()))
        .toList();
  }
}
