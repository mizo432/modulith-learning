package undecided.agiloom.priorityDecision.internal;

import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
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
    SnowflakeId productId, List<Item> items, @Nullable String remarks, SnowflakeId actorEmployeeId) {

  /**
   * 評価項目の入力（UC-PR-001 基本フロー3・4）。
   *
   * @param category 評価カテゴリ
   * @param name 項目名
   * @param weight 重み
   */
  record Item(EvaluationCategory category, String name, BigDecimal weight) {}
}
