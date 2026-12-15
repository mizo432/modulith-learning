package undecided.agiloom.releaseManagement.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブの記録に必要な、対象スプリントの情報（UC-AD-017 前置条件）。
 *
 * @param sprintId スプリントの ID
 * @param productId スプリントが属するプロダクトの ID（操作者の役割の判定に使う）
 */
public record RetrospectiveTargetSprint(SnowflakeId sprintId, SnowflakeId productId) {}
