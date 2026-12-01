package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ階層が設定されたイベント（EVT-BL-008）。
 *
 * @param parentItemId 親項目のID
 * @param childItemIds 設定された子項目のID一覧
 * @param scrumTeamId 対象のスクラムチームID
 * @param actorEmployeeId 設定した従業員のID
 * @param occurredAt 発生日時
 */
public record BacklogHierarchySet(
    @NonNull SnowflakeId parentItemId,
    @NonNull List<SnowflakeId> childItemIds,
    @NonNull SnowflakeId scrumTeamId,
    @NonNull SnowflakeId actorEmployeeId,
    @NonNull LocalDateTime occurredAt) {}
