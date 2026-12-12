package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-010「フィードバックからバックログ候補が作成された」（UC-SR-010 後置条件3）。
 *
 * <p>バックログへの実際の登録は行わず、このイベントで他のモジュールへ知らせる（UC-SR-009 制約1 自動登録禁止）。項目長と必須性の正本は
 * 項目辞書と UC-SR-010 本文とし、EVT-SR-010 のイベント属性一覧（タイトル 255 文字、説明 1000 文字、優先度は任意）は正本にしない。
 *
 * @param candidateId バックログ候補の ID
 * @param feedbackId 元のフィードバックの ID
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param type 種類
 * @param title タイトル
 * @param description 説明（任意）
 * @param priority 優先順位
 * @param createdAt 作成日時
 */
public record BacklogCandidateCreated(
    SnowflakeId candidateId,
    SnowflakeId feedbackId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    BacklogCandidateType type,
    String title,
    @Nullable String description,
    int priority,
    LocalDateTime createdAt) {}
