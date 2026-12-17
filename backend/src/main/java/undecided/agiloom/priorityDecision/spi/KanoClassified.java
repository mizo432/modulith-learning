package undecided.agiloom.priorityDecision.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-PR-004「Kano分類が行われた」（UC-PR-005 後置条件、基本フロー5 の完了後に発行する）。
 *
 * <p>EVT-PR-004 のペイロード（kanoResultId・requirementId・kanoCategory・evaluatedBy・evaluatedAt）を持つ。要求項目はシステムでは
 * バックログアイテムのため、requirementId は {@code backlogItemId} とする（docs/plans/issue-1020-plan.md M7）。今回は受信側を作らない
 * （D9）。
 *
 * @param kanoResultId 分類した Kano 分類結果の ID
 * @param backlogItemId 分類した要求項目（バックログアイテム）の ID
 * @param kanoCategory Kano カテゴリ
 * @param evaluatedBy 分類した従業員の ID（PO）
 * @param evaluatedAt 評価日時
 */
public record KanoClassified(
    SnowflakeId kanoResultId,
    SnowflakeId backlogItemId,
    KanoCategory kanoCategory,
    SnowflakeId evaluatedBy,
    LocalDateTime evaluatedAt) {}
