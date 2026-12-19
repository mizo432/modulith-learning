package undecided.agiloom.priorityDecision.internal;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位計算コマンド（UC-PR-008 基本フロー2〜3）。
 *
 * @param scrumTeamId 要求項目の優先順位を計算するスクラムチームの ID
 * @param actorEmployeeId 計算する従業員の ID（チームの PO であることを検証する）
 */
record CalculatePriorityCommand(SnowflakeId scrumTeamId, SnowflakeId actorEmployeeId) {}
