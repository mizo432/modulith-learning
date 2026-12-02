package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 意思決定が記録されたことを示すドメインイベント（EVT-BL-016）。
 *
 * @param decisionId 記録された意思決定ID
 * @param scrumTeamId 意思決定が属するスクラムチームID
 * @param content 決定内容
 * @param deciderEmployeeId 決定者の従業員ID
 * @param recorderEmployeeId 記録した従業員ID（操作者、プロダクトオーナー）
 * @param occurredAt 発生日時
 */
public record DecisionRecorded(
    SnowflakeId decisionId,
    SnowflakeId scrumTeamId,
    String content,
    SnowflakeId deciderEmployeeId,
    SnowflakeId recorderEmployeeId,
    LocalDateTime occurredAt) {}
