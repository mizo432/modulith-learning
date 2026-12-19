package undecided.agiloom.priorityDecision.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-PR-007「優先順位が計算された」（UC-PR-008 後置条件）。計算した要求項目ごとに 1 件ずつ発行する。
 *
 * <p>EVT-PR-007 のペイロード（スコアID・要求項目ID・優先順位・計算者・計算日時）を持つ。要求項目はシステムではバックログアイテムの
 * ため、要求項目ID は {@code backlogItemId} とする（docs/plans/issue-1023-plan.md M6）。今回は受信側を作らない。
 *
 * @param scoreId 計算した優先順位スコアの ID
 * @param backlogItemId 計算した要求項目（バックログアイテム）の ID
 * @param priority 計算した優先順位
 * @param calculatedBy 計算した従業員の ID（PO）
 * @param calculatedAt 計算日時
 */
public record PriorityCalculated(
    SnowflakeId scoreId,
    SnowflakeId backlogItemId,
    int priority,
    SnowflakeId calculatedBy,
    LocalDateTime calculatedAt) {}
