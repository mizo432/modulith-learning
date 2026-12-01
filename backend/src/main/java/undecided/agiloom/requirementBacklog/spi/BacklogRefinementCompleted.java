package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログリファインメントが完了したイベント（EVT-BL-020）。
 *
 * @param backlogItemId リファインメントが完了したバックログ項目のID
 * @param actorEmployeeId リファインメントを完了した従業員のID
 * @param occurredAt 発生日時
 */
public record BacklogRefinementCompleted(
    @NonNull SnowflakeId backlogItemId,
    @NonNull SnowflakeId actorEmployeeId,
    @NonNull LocalDateTime occurredAt) {}
