package undecided.agiloom.priorityDecision.internal;

import java.math.BigDecimal;
import java.util.List;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 評価項目の入力（UC-PR-001 基本フロー3・4、UC-PR-002 基本フロー3）。評価基準の定義と更新のコマンドで使う。
 *
 * @param category 評価カテゴリ
 * @param name 項目名
 * @param weight 重み
 */
record EvaluationCriterionItemInput(EvaluationCategory category, String name, BigDecimal weight) {

  /**
   * 入力の評価項目を、それぞれ Snowflake ID を採番して入力の順に評価項目にする。定義と更新で同じ変換を使う。
   *
   * @throws IllegalArgumentException 項目名・重みが評価項目の規則に反する場合
   */
  static List<EvaluationCriterionItem> toItems(
      List<EvaluationCriterionItemInput> inputs, SnowflakeIdGenerator snowflakeIdGenerator) {
    return inputs.stream()
        .map(
            input ->
                EvaluationCriterionItem.define(
                    snowflakeIdGenerator.nextIdValue(), input.category(), input.name(), input.weight()))
        .toList();
  }
}
