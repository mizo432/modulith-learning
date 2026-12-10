package undecided.agiloom.outcomeAdaptation.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員がスクラムチームの PO または SM かを判定するポート（UC-SR-001 制約3）。
 *
 * <p>PO/SM の正は productDiscovery モジュールにある。本モジュールから直接参照せず、
 * 依存を逆転させて実装は productDiscovery 側に置く。
 */
public interface ScrumTeamRoleCheck {

  /**
   * 従業員が指定したチームの PO または SM であるかを返します。
   *
   * @param scrumTeamId スクラムチームの ID
   * @param employeeId 従業員の ID
   * @return PO または SM であれば true。チームが存在しない場合は false
   */
  boolean isProductOwnerOrScrumMaster(SnowflakeId scrumTeamId, SnowflakeId employeeId);
}
