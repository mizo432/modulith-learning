package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題が登録されたことを示すドメインイベント（EVT-BL-001）。
 *
 * @param issueId 登録された課題ID
 * @param scrumTeamId 課題が属するスクラムチームID
 * @param title 課題名
 * @param registrantEmployeeId 登録した従業員ID（操作者）
 * @param occurredAt 発生日時
 */
public record IssueRegistered(
    SnowflakeId issueId,
    SnowflakeId scrumTeamId,
    String title,
    SnowflakeId registrantEmployeeId,
    LocalDateTime occurredAt) {}
