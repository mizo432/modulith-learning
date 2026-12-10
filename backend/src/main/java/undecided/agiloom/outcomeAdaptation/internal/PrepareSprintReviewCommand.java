package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review 準備コマンド（UC-SR-002）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param actorEmployeeId 準備を操作した従業員の ID（チームの PO・SM・開発者であることを検証する）
 * @param summary 成果（任意）
 * @param demoTargets デモ対象インクリメント
 * @param incompleteItems 完了していない Sprint Backlog 項目とその理由
 * @param proceedWithoutDemo デモ対象がないことを確認済みであれば true（代替フロー5a）
 */
record PrepareSprintReviewCommand(
    SnowflakeId sprintId,
    SnowflakeId actorEmployeeId,
    @Nullable String summary,
    List<DemoTarget> demoTargets,
    List<IncompleteItem> incompleteItems,
    boolean proceedWithoutDemo) {

  PrepareSprintReviewCommand {
    demoTargets = List.copyOf(demoTargets);
    incompleteItems = List.copyOf(incompleteItems);
  }

  /**
   * デモ対象インクリメント（INF-SR-04）。
   *
   * @param incrementName インクリメント名
   * @param description 説明（任意）
   * @param sprintBacklogItemId デモ対象の Sprint Backlog 項目の ID
   */
  record DemoTarget(
      String incrementName, @Nullable String description, SnowflakeId sprintBacklogItemId) {}

  /**
   * 完了していない Sprint Backlog 項目とその理由（代替フロー4a・制約2）。
   *
   * @param sprintBacklogItemId Sprint Backlog 項目の ID
   * @param reason 未完了の理由
   */
  record IncompleteItem(SnowflakeId sprintBacklogItemId, String reason) {}
}
