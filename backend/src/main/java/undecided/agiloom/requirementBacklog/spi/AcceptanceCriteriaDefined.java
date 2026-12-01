package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 受入条件が定義されたイベント（EVT-BL-011）。
 *
 * @param acceptanceCriterionId 定義された受入条件のID
 * @param backlogItemId 受入条件が定義されたバックログ項目のID
 * @param conditionName 定義された受入条件の名前
 * @param actorEmployeeId 定義した従業員のID
 * @param occurredAt 発生日時
 */
public record AcceptanceCriteriaDefined(
    @NonNull SnowflakeId acceptanceCriterionId,
    @NonNull SnowflakeId backlogItemId,
    @NonNull String conditionName,
    @NonNull SnowflakeId actorEmployeeId,
    @NonNull LocalDateTime occurredAt) {}
