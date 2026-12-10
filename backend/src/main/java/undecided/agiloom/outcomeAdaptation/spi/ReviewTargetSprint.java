package undecided.agiloom.outcomeAdaptation.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の開始判定に必要な、対象 Sprint の情報。
 *
 * @param sprintId Sprint の ID
 * @param scrumTeamId Sprint を担当するスクラムチームの ID
 * @param ended Sprint が終了済み（完了）であれば true
 */
public record ReviewTargetSprint(SnowflakeId sprintId, SnowflakeId scrumTeamId, boolean ended) {}
