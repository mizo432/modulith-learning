package undecided.agiloom.priorityDecision.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準定義コマンド（UC-PR-001）。
 *
 * @param productId 評価基準を定義するプロダクトの ID
 * @param items 評価項目（入力の順）
 * @param remarks 備考（任意）
 * @param actorEmployeeId 定義を操作した従業員の ID（PO であることを検証する）
 */
record DefineEvaluationCriteriaCommand(
    SnowflakeId productId,
    List<EvaluationCriterionItemInput> items,
    @Nullable String remarks,
    SnowflakeId actorEmployeeId) {}
