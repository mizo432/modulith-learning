package undecided.agiloom.outcomeAdaptation.internal;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review 終了コマンド（UC-SR-013）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param actorEmployeeId 終了を操作する従業員の ID（PO または SM であることを検証する、制約1）
 */
record EndSprintReviewCommand(SnowflakeId sprintId, SnowflakeId actorEmployeeId) {}
