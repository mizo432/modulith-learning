package undecided.agiloom.priorityDecision.internal;

import java.math.BigDecimal;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 1 つの要求項目の優先順位の計算結果（UC-PR-008 基本フロー3）。
 *
 * @param backlogItemId 要求項目（バックログアイテム）の ID
 * @param score 計算スコア（0〜100、小数 2 桁、BR-PR-02）
 * @param priority 優先順位（1 から、同点は同じ順位）
 */
record CalculatedPriority(SnowflakeId backlogItemId, BigDecimal score, int priority) {}
