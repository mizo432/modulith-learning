package undecided.agiloom.releaseManagement.internal;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標定義コマンド（UC-AD-010）。
 *
 * @param releasePlanId 対象のリリース計画の ID
 * @param name 指標名
 * @param targetValue 目標値（正の整数）
 * @param measurementMethod 測定方法
 * @param measurementFrequency 測定頻度（カテゴリーのコード値）
 * @param unit 単位
 * @param actorEmployeeId 定義を操作した従業員の ID（PO であることを検証する）
 */
record DefineReleaseSuccessMetricCommand(
    SnowflakeId releasePlanId,
    String name,
    long targetValue,
    String measurementMethod,
    String measurementFrequency,
    String unit,
    SnowflakeId actorEmployeeId) {}
