package undecided.agiloom.outcomeAdaptation.spi;

import java.util.Optional;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の対象 Sprint の Sprint Goal を照会するポート（UC-SR-005 基本フロー2）。
 *
 * <p>Sprint Goal の正は sprintExecution モジュールにある。本モジュールから直接参照せず、
 * 依存を逆転させて実装は sprintExecution 側に置く。
 */
public interface ReviewSprintGoalQuery {

  /**
   * 対象 Sprint の Sprint Goal を返します。
   *
   * @param sprintId Sprint の ID
   * @return Sprint Goal。未設定または論理削除済みの場合は空
   */
  Optional<ReviewSprintGoal> findBySprintId(SnowflakeId sprintId);
}
