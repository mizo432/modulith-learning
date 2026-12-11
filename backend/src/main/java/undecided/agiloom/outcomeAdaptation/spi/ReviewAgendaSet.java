package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-004「Review議題が設定された」（UC-SR-004 後置条件2）。設定した議題 1 件ごとに発行する。
 *
 * <p>フィールドの長さなどの正本は INF-SR-03 と項目辞書とし、EVT-SR-004 のイベント属性一覧は正本にしない。
 *
 * @param agendaId 議題の ID
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param title 議題名
 * @param description 説明（任意）
 * @param agendaType 区分
 * @param displayOrder 順序（1 から）
 * @param setBy 議題を設定した従業員の ID（チームの PO または SM）
 * @param setAt 設定日時
 */
public record ReviewAgendaSet(
    SnowflakeId agendaId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    String title,
    @Nullable String description,
    ReviewAgendaType agendaType,
    int displayOrder,
    SnowflakeId setBy,
    LocalDateTime setAt) {}
