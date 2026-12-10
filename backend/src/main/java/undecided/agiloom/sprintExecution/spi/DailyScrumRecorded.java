package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デイリースクラムが記録されたことを表すイベント（EVT-SP-013、UC-SP-016）。
 *
 * <p>参加者（participant_ids）は物理データモデル・UC にない項目のため持たない。
 *
 * @param dailyScrumId 記録のID
 * @param sprintId 対象スプリントのID
 * @param scrumDate 実施日
 * @param yesterdayWork 昨日の作業（未入力の場合は null）
 * @param todayWork 今日の予定（未入力の場合は null）
 * @param blockers 障害（未入力の場合は null）
 * @param goalStatus Sprint Goal に向けた状況
 * @param planAdjustment 計画調整（未入力の場合は null）
 * @param createdBy 記録した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record DailyScrumRecorded(
    SnowflakeId dailyScrumId,
    SnowflakeId sprintId,
    LocalDate scrumDate,
    @Nullable String yesterdayWork,
    @Nullable String todayWork,
    @Nullable String blockers,
    String goalStatus,
    @Nullable String planAdjustment,
    SnowflakeId createdBy,
    LocalDateTime occurredAt) {}
