package undecided.agiloom.priorityDecision.internal;

import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準更新コマンド（UC-PR-002）。
 *
 * @param productId 評価基準を更新するプロダクトの ID
 * @param items 更新後の評価項目（入力の順）
 * @param reason 変更理由（UC-PR-002 制約2）
 * @param actorEmployeeId 更新を操作した従業員の ID（PO であることを検証する）
 */
record UpdateEvaluationCriteriaCommand(
    SnowflakeId productId,
    List<EvaluationCriterionItemInput> items,
    String reason,
    SnowflakeId actorEmployeeId) {}
