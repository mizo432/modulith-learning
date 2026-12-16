package undecided.agiloom.priorityDecision.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員が、優先順位決定の操作に必要なプロダクトでの役割を持つかを判定するポート。
 *
 * <p>プロダクトとスクラムチームの正は productDiscovery モジュールにある。本モジュールから直接参照せず、依存を逆転させて実装は
 * productDiscovery 側に置く。
 */
public interface PriorityDecisionRoleCheck {

  /**
   * 従業員が、指定したプロダクトのいずれかのチームの PO であるかを返します。評価基準の定義と更新は PO だけに許す（UC-PR-001・
   * UC-PR-002 関連アクター ACT-02、EVT-PR-001・EVT-PR-002 権限要件）ため、SM と開発者は含めません。
   *
   * @param productId プロダクトの ID
   * @param employeeId 従業員の ID
   * @return PO であれば true。プロダクトが存在しない（論理削除済みを含む）、またはチームがない場合は false
   */
  boolean isProductOwner(SnowflakeId productId, SnowflakeId employeeId);
}
