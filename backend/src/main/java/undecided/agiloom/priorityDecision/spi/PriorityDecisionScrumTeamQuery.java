package undecided.agiloom.priorityDecision.spi;

import java.util.Optional;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位決定で扱うスクラムチームを照会するポート。
 *
 * <p>スクラムチームの正は productDiscovery モジュールにある。本モジュールから直接参照せず、依存を逆転させて実装は productDiscovery
 * 側に置く（docs/plans/issue-1023-plan.md D3）。
 */
public interface PriorityDecisionScrumTeamQuery {

  /**
   * スクラムチームが属するプロダクトの ID を返します。優先順位の計算（UC-PR-008）で、前置条件「対象のチームが存在すること」と、
   * プロダクトの評価基準の照会に使います。プロダクトが論理削除済みでも ID を返します。論理削除済みのプロダクトのチームの操作は、
   * {@link PriorityDecisionRoleCheck} の役割の判定で拒否します。
   *
   * @param scrumTeamId スクラムチームの ID
   * @return プロダクトの ID。チームが存在しない場合は空
   */
  Optional<SnowflakeId> findProductId(SnowflakeId scrumTeamId);
}
