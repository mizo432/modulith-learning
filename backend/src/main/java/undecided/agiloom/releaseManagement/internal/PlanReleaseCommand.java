package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース計画コマンド（UC-AD-001）。
 *
 * @param productId 対象プロダクトの ID
 * @param name リリース名
 * @param targetVersion 対象バージョン
 * @param plannedDate 計画日付
 * @param dependencies 依存関係（任意）
 * @param actorEmployeeId 計画を操作した従業員の ID（PO または開発者であることを検証する）
 */
record PlanReleaseCommand(
    SnowflakeId productId,
    String name,
    String targetVersion,
    LocalDate plannedDate,
    @Nullable String dependencies,
    SnowflakeId actorEmployeeId) {}
