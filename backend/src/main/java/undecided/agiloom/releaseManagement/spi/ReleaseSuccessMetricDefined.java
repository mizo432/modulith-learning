package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-007「成功指標が定義された」（UC-AD-010 後置条件）。
 *
 * <p>EVT 属性一覧の metricId・指標名・目標値・測定方法・測定頻度・単位・作成者・作成日時を持つ。関連付けたリリース計画を受信側が
 * 特定できるよう、リリース計画の ID も持つ。作成者は従業員の ID で持つ（docs/plans/issue-783-plan.md R10）。
 *
 * @param successMetricId 登録した成功指標の ID
 * @param releasePlanId 関連付けたリリース計画の ID
 * @param name 指標名
 * @param targetValue 目標値（正の整数）
 * @param measurementMethod 測定方法
 * @param measurementFrequency 測定頻度（カテゴリーのコード値）
 * @param unit 単位
 * @param createdBy 定義した従業員の ID（PO）
 * @param createdAt 作成日時
 */
public record ReleaseSuccessMetricDefined(
    SnowflakeId successMetricId,
    SnowflakeId releasePlanId,
    String name,
    long targetValue,
    String measurementMethod,
    String measurementFrequency,
    String unit,
    SnowflakeId createdBy,
    LocalDateTime createdAt) {}
