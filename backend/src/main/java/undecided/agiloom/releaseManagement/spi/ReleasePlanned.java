package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-001「リリースが計画された」（UC-AD-001 後置条件）。
 *
 * @param releasePlanId 登録したリリース計画の ID
 * @param productId 対象プロダクトの ID
 * @param name リリース名
 * @param targetVersion 対象バージョン
 * @param plannedDate 計画日付
 * @param dependencies 依存関係（任意）
 * @param createdBy 計画した従業員の ID（PO または開発者）
 * @param createdAt 作成日時
 */
public record ReleasePlanned(
    SnowflakeId releasePlanId,
    SnowflakeId productId,
    String name,
    String targetVersion,
    LocalDate plannedDate,
    @Nullable String dependencies,
    SnowflakeId createdBy,
    LocalDateTime createdAt) {}
