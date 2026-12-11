package undecided.agiloom.outcomeAdaptation.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員のスクラムチームでの役割を判定するポート（UC-SR-001 制約3、UC-SR-002 SR-02 制約1）。
 *
 * <p>PO/SM・メンバーの正は productDiscovery モジュールにある。本モジュールから直接参照せず、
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

  /**
   * 従業員が指定したチームの PO・SM・開発者（メンバー）のいずれかであるかを返します。
   *
   * @param scrumTeamId スクラムチームの ID
   * @param employeeId 従業員の ID
   * @return PO・SM・メンバーのいずれかであれば true。チームが存在しない場合は false
   */
  boolean isTeamMember(SnowflakeId scrumTeamId, SnowflakeId employeeId);

  /**
   * 従業員が指定したチームの PO であるかを返します（UC-SR-008 制約2 PO のみがフィードバックを分類できる）。
   *
   * @param scrumTeamId スクラムチームの ID
   * @param employeeId 従業員の ID
   * @return PO であれば true。チームが存在しない、または PO が未設定の場合は false
   */
  boolean isProductOwner(SnowflakeId scrumTeamId, SnowflakeId employeeId);
}
