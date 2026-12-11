package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaType;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Review議題設定コマンド（UC-SR-004）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param actorEmployeeId 議題を設定する従業員の ID（チームの PO または SM であることを検証する）
 * @param agendaItems 設定する議題。並び順がそのまま議題の順序（1 から）になる
 */
record SetReviewAgendaCommand(
    SnowflakeId sprintId, SnowflakeId actorEmployeeId, List<AgendaItem> agendaItems) {

  SetReviewAgendaCommand {
    agendaItems = List.copyOf(agendaItems);
  }

  /**
   * Review議題（INF-SR-03）。
   *
   * @param agendaType 区分
   * @param title 議題名
   * @param description 説明（任意）
   */
  record AgendaItem(ReviewAgendaType agendaType, String title, @Nullable String description) {}
}
