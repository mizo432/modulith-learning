package undecided.agiloom.releaseManagement.spi;

import java.util.Optional;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブの対象スプリントを照会するポート（UC-AD-017 前置条件「スプリントが既に存在すること」）。
 *
 * <p>スプリントの正は sprintExecution モジュールにある。本モジュールから直接参照せず、依存を逆転させて実装は sprintExecution 側に
 * 置く。
 */
public interface RetrospectiveTargetSprintQuery {

  /**
   * 対象スプリントを返します。
   *
   * @param sprintId スプリントの ID
   * @return スプリントが存在しない（論理削除済みを含む）場合は空
   */
  Optional<RetrospectiveTargetSprint> findById(SnowflakeId sprintId);
}
