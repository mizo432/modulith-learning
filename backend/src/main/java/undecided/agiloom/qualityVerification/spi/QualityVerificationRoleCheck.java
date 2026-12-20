package undecided.agiloom.qualityVerification.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員が、品質検証の操作に必要な役割を持つかを判定するポート。どの単位でどの役割を判定するかと、そのメソッドを使う操作は、各メソッドに
 * 書く。
 *
 * <p>スクラムチームの正は productDiscovery モジュールにある。本モジュールから直接参照せず、依存を逆転させて実装は productDiscovery
 * 側に置く。
 */
public interface QualityVerificationRoleCheck {

  /**
   * 従業員が、指定したスクラムチームの SM または開発者であるかを返します。Definition of Done の定義（UC-QL-001）と更新（UC-QL-002）は、
   * 対象チームの SM と開発者に許す（関連アクター ACT-03・ACT-04、docs/plans/issue-1033-plan.md M4）ため、PO は含めません。開発者は、
   * メンバーに含まれ PO でも SM でもない従業員とします。
   *
   * @param scrumTeamId スクラムチームの ID
   * @param employeeId 従業員の ID
   * @return SM または開発者であれば true。チームが存在しない、またはチームのプロダクトが論理削除済みの場合は false
   */
  boolean isScrumMasterOrDeveloperOfTeam(SnowflakeId scrumTeamId, SnowflakeId employeeId);
}
