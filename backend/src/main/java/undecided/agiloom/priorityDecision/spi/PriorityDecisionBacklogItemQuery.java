package undecided.agiloom.priorityDecision.spi;

import java.util.List;
import java.util.Optional;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位決定で扱う要求項目（バックログアイテム）を照会するポート。どの操作が使うかは各メソッドに書く。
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

  /**
   * スクラムチームの、優先順位を計算する要求項目の ID を返します。優先順位の計算（UC-PR-008）で、計算と評価の完了の判定（代替フロー
   * 3a）の対象を決めるのに使います。完了（DONE）した要求項目は対象にしません（docs/plans/issue-1023-plan.md M3・D4）。
   *
   * @param scrumTeamId スクラムチームの ID
   * @return DONE 以外の要求項目の ID（ID の昇順）。チームに要求項目がない場合は空の一覧
   */
  List<SnowflakeId> findBacklogItemIdsToPrioritize(SnowflakeId scrumTeamId);
}
