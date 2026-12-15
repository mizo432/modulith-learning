package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション記録コマンド（UC-AD-019）。
 *
 * @param retrospectiveId 改善アクションを付けるレトロスペクティブの ID
 * @param name アクション名
 * @param content 内容（UC-AD-019 の「改善アクション」）
 * @param assignee 担当者の名前
 * @param dueDate 期限
 * @param actorEmployeeId 記録を操作した従業員の ID（SM または開発者であることを検証する）
 */
record RecordImprovementActionCommand(
    SnowflakeId retrospectiveId,
    String name,
    String content,
    String assignee,
    LocalDate dueDate,
    SnowflakeId actorEmployeeId) {}
