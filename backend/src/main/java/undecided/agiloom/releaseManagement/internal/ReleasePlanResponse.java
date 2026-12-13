package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース計画のレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id リリース計画の ID
 * @param productId 対象プロダクトの ID
 * @param name リリース名
 * @param targetVersion 対象バージョン
 * @param plannedDate 計画日付
 * @param dependencies 依存関係（未入力なら null）
 * @param status 状態（コード値）
 * @param createdBy 作成者（従業員の ID）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record ReleasePlanResponse(
    String id,
    String productId,
    String name,
    String targetVersion,
    LocalDate plannedDate,
    @Nullable String dependencies,
    ReleasePlanStatus status,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static ReleasePlanResponse from(ReleasePlan plan) {
    return new ReleasePlanResponse(
        idString(plan.getId()),
        idString(plan.getProductId()),
        plan.getName(),
        plan.getTargetVersion(),
        plan.getPlannedDate(),
        plan.getDependencies(),
        plan.getStatus(),
        idString(plan.getCreatedBy()),
        plan.getCreatedAt(),
        plan.getUpdatedAt());
  }

  /** ID を応答用の文字列にする（JavaScript の Number 精度対策）。 */
  private static String idString(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
