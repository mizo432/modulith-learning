package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題が更新されたことを示すドメインイベント（EVT-BL-002）。
 *
 * @param issueId 更新された課題ID
 * @param scrumTeamId 課題が属するスクラムチームID
 * @param title 更新後の課題名
 * @param actorEmployeeId 更新した従業員ID（操作者）
 * @param status 更新後の状態
 * @param urgency 更新後の緊急度（未設定の場合は null）
 * @param occurredAt 発生日時
 */
public record IssueUpdated(
    SnowflakeId issueId,
    SnowflakeId scrumTeamId,
    String title,
    SnowflakeId actorEmployeeId,
    RegisteredIssueStatus status,
    @Nullable RegisteredIssueUrgency urgency,
    LocalDateTime occurredAt) {}
