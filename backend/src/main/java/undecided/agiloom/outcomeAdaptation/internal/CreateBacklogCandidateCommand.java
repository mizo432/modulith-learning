package undecided.agiloom.outcomeAdaptation.internal;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ候補作成コマンド（UC-SR-010）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param feedbackId 元のフィードバックの ID
 * @param actorEmployeeId 作成する従業員の ID（チームの PO であることを検証する）
 * @param type 種類
 * @param title タイトル
 * @param description 説明（任意）
 * @param priority 優先順位
 */
record CreateBacklogCandidateCommand(
    SnowflakeId sprintId,
    SnowflakeId feedbackId,
    SnowflakeId actorEmployeeId,
    BacklogCandidateType type,
    String title,
    @Nullable String description,
    int priority) {}
