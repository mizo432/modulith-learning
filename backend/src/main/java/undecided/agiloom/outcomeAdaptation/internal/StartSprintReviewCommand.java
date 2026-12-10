package undecided.agiloom.outcomeAdaptation.internal;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review 開始コマンド（UC-SR-001）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param actorEmployeeId 開始を操作した従業員の ID（PO または SM であることを検証する）
 */
record StartSprintReviewCommand(SnowflakeId sprintId, SnowflakeId actorEmployeeId) {}
