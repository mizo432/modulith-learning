package undecided.agiloom.priorityDecision.internal;

import java.util.List;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価が未完了の要求項目（UC-PR-008 代替フロー3a「未評価項目をリスト表示する」）。
 *
 * @param backlogItemId 要求項目（バックログアイテム）の ID
 * @param missingCategories まだ評価されていないカテゴリ（{@link EvaluationCategory} の定義順）
 */
record UnevaluatedBacklogItem(SnowflakeId backlogItemId, List<EvaluationCategory> missingCategories) {}
