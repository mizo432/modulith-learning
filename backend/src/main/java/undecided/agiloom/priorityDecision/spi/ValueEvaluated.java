package undecided.agiloom.priorityDecision.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-PR-003「価値が評価された」（UC-PR-004 後置条件、基本フロー5 の完了後に発行する）。
 *
 * <p>EVT-PR-003 のペイロード（scoreId・requirementId・valueScore・evaluatedBy・evaluatedAt）を持つ。要求項目はシステムでは
 * バックログアイテムのため、requirementId は {@code backlogItemId} とする（docs/plans/issue-1019-plan.md M7）。今回は受信側を作らない
 * （D10）。
 *
 * @param scoreId 評価した優先順位スコアの ID
 * @param backlogItemId 評価した要求項目（バックログアイテム）の ID
 * @param valueScore 価値スコア
 * @param evaluatedBy 評価した従業員の ID（PO）
 * @param evaluatedAt 評価日時
 */
public record ValueEvaluated(
    SnowflakeId scoreId,
    SnowflakeId backlogItemId,
    int valueScore,
    SnowflakeId evaluatedBy,
    LocalDateTime evaluatedAt) {}
