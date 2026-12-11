package undecided.agiloom.outcomeAdaptation.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint 成果の確認で示す、対象 Sprint の Sprint Goal（UC-SR-005 基本フロー2）。
 *
 * @param sprintGoalId Sprint Goal の ID
 * @param goalDescription Sprint Goal の目的
 */
public record ReviewSprintGoal(SnowflakeId sprintGoalId, String goalDescription) {}
