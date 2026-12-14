package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-008「成功指標が更新された」（UC-AD-011 後置条件）。
 *
 * <p>EVT 属性一覧の「更新内容」は、更新後の目標値・測定方法・測定頻度の 3 項目として持つ。更新者は従業員の ID で持つ。関連付いた
 * リリース計画を受信側が特定できるよう、リリース計画の ID も持つ（docs/plans/issue-784-plan.md U5）。
 *
 * @param successMetricId 更新した成功指標の ID
 * @param releasePlanId 成功指標が関連付くリリース計画の ID
 * @param targetValue 更新後の目標値（正の整数）
 * @param measurementMethod 更新後の測定方法
 * @param measurementFrequency 更新後の測定頻度（カテゴリーのコード値）
 * @param updatedBy 更新した従業員の ID（PO）
 * @param updatedAt 更新日時
 */
public record ReleaseSuccessMetricUpdated(
    SnowflakeId successMetricId,
    SnowflakeId releasePlanId,
    long targetValue,
    String measurementMethod,
    String measurementFrequency,
    SnowflakeId updatedBy,
    LocalDateTime updatedAt) {}
