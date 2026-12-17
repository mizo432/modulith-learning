package undecided.agiloom.priorityDecision.internal;

import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano 分類コマンド（UC-PR-005）。
 *
 * @param backlogItemId 分類する要求項目（バックログアイテム）の ID
 * @param kanoCategory Kano カテゴリ
 * @param actorEmployeeId 分類を操作した従業員の ID（要求項目の所属チームの PO であることを検証する）
 */
record ClassifyKanoCategoryCommand(
    SnowflakeId backlogItemId, KanoCategory kanoCategory, SnowflakeId actorEmployeeId) {}
