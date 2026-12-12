package undecided.agiloom.sprintExecution.internal;

import java.util.Optional;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Scope Change（INF-SP-13）のリポジトリ。 */
public interface SprintScopeChangeRepository extends CrudRepository<SprintScopeChange, SnowflakeId> {

  /**
   * タスクの最新の記録を返す（UC-SP-024 の状態不整合の判定に使う）。
   *
   * <p>記録日時の降順、同じ日時は ID（Snowflake ID は採番順に大きくなる）の降順で先頭の1件とする。
   *
   * @param taskId 対象タスクのID
   * @return 最新の記録。記録がない場合は空
   */
  Optional<SprintScopeChange> findFirstByTaskIdOrderByChangedAtDescIdDesc(SnowflakeId taskId);
}
