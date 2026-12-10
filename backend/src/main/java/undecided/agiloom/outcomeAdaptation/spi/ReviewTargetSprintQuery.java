package undecided.agiloom.outcomeAdaptation.spi;

import java.util.Optional;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の対象 Sprint を照会するポート（UC-SR-001 前置条件・制約1）。
 *
 * <p>Sprint の正は sprintExecution モジュールにある。本モジュールから直接参照せず、
 * 依存を逆転させて実装は sprintExecution 側に置く。
 */
public interface ReviewTargetSprintQuery {

  /**
   * 対象 Sprint を返します。
   *
   * @param sprintId Sprint の ID
   * @return Sprint が存在しない（論理削除済みを含む）場合は空
   */
  Optional<ReviewTargetSprint> findById(SnowflakeId sprintId);
}
