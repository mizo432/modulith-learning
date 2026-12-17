package undecided.agiloom.priorityDecision.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-PR-005「リスクが評価された」（UC-PR-006 後置条件、基本フロー6 の完了後に発行する）。
 *
 * <p>EVT-PR-005 のペイロード（riskId・requirementId・riskLevel・evaluatedBy・evaluatedAt）を持つ。要求項目はシステムでは
 * バックログアイテムのため、requirementId は {@code backlogItemId} とする（docs/plans/issue-1021-plan.md M9）。今回は受信側を
 * 作らない。
 *
 * @param riskId 評価したリスク評価結果の ID
 * @param backlogItemId 評価した要求項目（バックログアイテム）の ID
 * @param riskLevel リスクレベル
 * @param evaluatedBy 評価した従業員の ID（PO または開発者）
 * @param evaluatedAt 評価日時
 */
public record RiskEvaluated(
    SnowflakeId riskId,
    SnowflakeId backlogItemId,
    RiskLevel riskLevel,
    SnowflakeId evaluatedBy,
    LocalDateTime evaluatedAt) {}
