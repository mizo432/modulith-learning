package undecided.agiloom.priorityDecision.internal;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 価値評価コマンド（UC-PR-004）。
 *
 * @param backlogItemId 評価する要求項目（バックログアイテム）の ID
 * @param valueScore 価値スコア
 * @param actorEmployeeId 評価を操作した従業員の ID（要求項目の所属チームの PO であることを検証する）
 */
record EvaluateValueCommand(SnowflakeId backlogItemId, int valueScore, SnowflakeId actorEmployeeId) {}
