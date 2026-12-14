package undecided.agiloom.releaseManagement.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員がリリースの計画・更新とリリースノートの作成をできるかを判定するポート（UC-AD-001・UC-AD-002・UC-AD-004 関連アクター ACT-02 PO・ACT-04 開発チーム）。
 *
 * <p>プロダクトとスクラムチームの正は productDiscovery モジュールにある。本モジュールから直接参照せず、
 * 依存を逆転させて実装は productDiscovery 側に置く。
 */
public interface ReleasePlanningRoleCheck {

  /**
   * 従業員が、指定したプロダクトのいずれかのチームの PO または開発者（メンバーで PO でも SM でもない従業員）であるかを返します。
   *
   * @param productId プロダクトの ID
   * @param employeeId 従業員の ID
   * @return PO または開発者であれば true。プロダクトが存在しない（論理削除済みを含む）、またはチームがない場合は false
   */
  boolean isProductOwnerOrDeveloper(SnowflakeId productId, SnowflakeId employeeId);
}
