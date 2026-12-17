package undecided.agiloom.priorityDecision.spi;

import java.util.Optional;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位決定で評価・分類する要求項目（バックログアイテム）を照会するポート。
 *
 * <p>バックログアイテムの正は requirementBacklog モジュールにある。本モジュールから直接参照せず、依存を逆転させて実装は
 * requirementBacklog 側に置く（docs/plans/issue-1019-plan.md D3）。
 */
public interface PriorityDecisionBacklogItemQuery {

  /**
   * 要求項目が属するスクラムチームの ID を返します。要求項目を対象にする操作で、前置条件「対象の要求項目が存在すること」と、
   * 操作者がそのチームで操作に必要な役割を持つかの判定に使います。操作ごとに求める役割は {@link PriorityDecisionRoleCheck} の
   * 各メソッドに書きます。
   *
   * @param backlogItemId 要求項目（バックログアイテム）の ID
   * @return 所属チームの ID。要求項目が存在しない場合は空
   */
  Optional<SnowflakeId> findScrumTeamId(SnowflakeId backlogItemId);
}
