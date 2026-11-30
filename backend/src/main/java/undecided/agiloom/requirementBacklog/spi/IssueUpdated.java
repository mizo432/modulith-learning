package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題が更新されたことを示すドメインイベント（EVT-BL-002）。
 *
 * @param issueId 更新された課題ID
 * @param scrumTeamId 課題が属するスクラムチームID
 * @param title 更新後の課題名
 * @param actorEmployeeId 更新した従業員ID（操作者）
 * @param occurredAt 発生日時
 */
public record IssueUpdated(
    SnowflakeId issueId,
    SnowflakeId scrumTeamId,
    String title,
    SnowflakeId actorEmployeeId,
    LocalDateTime occurredAt) {}
