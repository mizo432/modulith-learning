package undecided.agiloom.releaseManagement.internal;

import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション更新コマンド（UC-AD-020）。
 *
 * @param retrospectiveId 改善アクションが属するレトロスペクティブの ID
 * @param improvementActionId 更新する改善アクションの ID
 * @param progress 進捗
 * @param status 更新後の状態
 * @param actorEmployeeId 更新を操作した従業員の ID（SM または開発者であることを検証する）
 */
record UpdateImprovementActionCommand(
    SnowflakeId retrospectiveId,
    SnowflakeId improvementActionId,
    String progress,
    ImprovementActionStatus status,
    SnowflakeId actorEmployeeId) {}
