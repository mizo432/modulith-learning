package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDateTime;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricStatus;

/**
 * 成功指標のレスポンス（UC-AD-010 の 201 の応答）。ID は JavaScript の Number 精度対策のため文字列で返す。目標値は桁数の上限
 * （{@link ReleaseSuccessMetric#TARGET_VALUE_MAX_DIGITS}）により JavaScript で正確に扱えるため、数値で返す。
 *
 * @param id 成功指標の ID
 * @param releasePlanId 関連付けたリリース計画の ID
 * @param name 指標名
 * @param targetValue 目標値
 * @param measurementMethod 測定方法
 * @param measurementFrequency 測定頻度（カテゴリーのコード値）
 * @param unit 単位
 * @param status 状態（コード値）
 * @param createdBy 作成者（従業員の ID）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record ReleaseSuccessMetricResponse(
    String id,
    String releasePlanId,
    String name,
    long targetValue,
    String measurementMethod,
    String measurementFrequency,
    String unit,
    ReleaseSuccessMetricStatus status,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static ReleaseSuccessMetricResponse from(ReleaseSuccessMetric metric) {
    return new ReleaseSuccessMetricResponse(
        ResponseIds.of(metric.getId()),
        ResponseIds.of(metric.getReleasePlanId()),
        metric.getName(),
        metric.getTargetValue(),
        metric.getMeasurementMethod(),
        metric.getMeasurementFrequency(),
        metric.getUnit(),
        metric.getStatus(),
        ResponseIds.of(metric.getCreatedBy()),
        metric.getCreatedAt(),
        metric.getUpdatedAt());
  }
}
