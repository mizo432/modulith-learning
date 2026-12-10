package undecided.agiloom.outcomeAdaptation.spi;

import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の対象 Sprint の Sprint Backlog を照会するポート（UC-SR-002 基本フロー4・制約2・3）。
 *
 * <p>Sprint Backlog の正は sprintExecution モジュールにある。本モジュールから直接参照せず、
 * 依存を逆転させて実装は sprintExecution 側に置く。
 */
public interface ReviewSprintBacklogQuery {

  /**
   * 対象 Sprint の Sprint Backlog 項目を返します。
   *
   * @param sprintId Sprint の ID
   * @return 論理削除済みを除く項目。項目がない場合は空
   */
  List<ReviewSprintBacklogItem> findBySprintId(SnowflakeId sprintId);
}
