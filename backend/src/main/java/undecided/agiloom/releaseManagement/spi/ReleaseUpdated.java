package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-002「リリースが更新された」（UC-AD-002 後置条件）。更新内容は更新後の値で持つ。
 *
 * @param releasePlanId 更新したリリース計画の ID
 * @param productId 対象プロダクトの ID
 * @param name 更新後のリリース名
 * @param targetVersion 更新後の対象バージョン
 * @param plannedDate 更新後の計画日付
 * @param dependencies 更新後の依存関係（任意）
 * @param updatedBy 更新した従業員の ID（PO または開発者）
 * @param updatedAt 更新日時
 */
public record ReleaseUpdated(
    SnowflakeId releasePlanId,
    SnowflakeId productId,
    String name,
    String targetVersion,
    LocalDate plannedDate,
    @Nullable String dependencies,
    SnowflakeId updatedBy,
    LocalDateTime updatedAt) {}
