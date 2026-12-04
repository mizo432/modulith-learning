package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 業務ルールが登録されたイベント（EVT-BL-017）。
 *
 * @param backlogItemId 業務ルールが登録されたバックログ項目のID
 * @param rule 登録された業務ルールの内容
 * @param actorEmployeeId 登録した従業員のID
 * @param occurredAt 発生日時
 */
public record BusinessRuleRegistered(
    @NonNull SnowflakeId backlogItemId,
    @Nullable String rule,
    @NonNull SnowflakeId actorEmployeeId,
    @NonNull LocalDateTime occurredAt) {}
