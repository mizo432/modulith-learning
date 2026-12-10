package undecided.agiloom.outcomeAdaptation.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の準備で照合に使う、対象 Sprint の Sprint Backlog 項目（UC-SR-002）。
 *
 * @param sprintBacklogItemId Sprint Backlog 項目の ID
 * @param done 完了（Definition of Done を満たしている）であれば true
 */
public record ReviewSprintBacklogItem(SnowflakeId sprintBacklogItemId, boolean done) {}
