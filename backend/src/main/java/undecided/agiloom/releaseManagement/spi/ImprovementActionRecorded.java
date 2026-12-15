package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDate;
import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-012「改善アクションが記録された」（UC-AD-019 後置条件）。
 *
 * <p>EVT 属性一覧の actionId・アクション名・内容・担当者・期限・作成者・作成日時に、関連レトロスペクティブの ID を加えて持つ。優先度は
 * 作らないため持たない（docs/plans/issue-792-plan.md R9）。
 *
 * @param improvementActionId 記録した改善アクションの ID
 * @param retrospectiveId 関連レトロスペクティブの ID
 * @param name アクション名
 * @param content 内容
 * @param assignee 担当者の名前
 * @param dueDate 期限
 * @param createdBy 作成者（記録した従業員の ID）
 * @param createdAt 作成日時
 */
public record ImprovementActionRecorded(
    SnowflakeId improvementActionId,
    SnowflakeId retrospectiveId,
    String name,
    String content,
    String assignee,
    LocalDate dueDate,
    SnowflakeId createdBy,
    LocalDateTime createdAt) {}
