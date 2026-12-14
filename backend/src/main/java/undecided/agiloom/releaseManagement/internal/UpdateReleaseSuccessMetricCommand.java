package undecided.agiloom.releaseManagement.internal;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標更新コマンド（UC-AD-011）。
 *
 * @param releasePlanId 成功指標が属するリリース計画の ID
 * @param successMetricId 更新する成功指標の ID
 * @param targetValue 目標値（正の整数）
 * @param measurementMethod 測定方法
 * @param measurementFrequency 測定頻度（カテゴリーのコード値）
 * @param actorEmployeeId 更新を操作した従業員の ID（PO であることを検証する）
 */
record UpdateReleaseSuccessMetricCommand(
    SnowflakeId releasePlanId,
    SnowflakeId successMetricId,
    long targetValue,
    String measurementMethod,
    String measurementFrequency,
    SnowflakeId actorEmployeeId) {}
