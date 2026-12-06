package undecided.association.relationshipMgmt.personRole.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 組織が所属先として有効かを判定するポートです（RL-AS-PERSON-06 所属組織の有効性チェック）。
 *
 * <p>組織の正は orgRole モジュールにあるが、orgRole は既に本モジュールの {@link AffiliationQuery} に依存しているため、
 * 本モジュールから orgRole を直接参照するとモジュール循環になる。依存を逆転させ、実装は orgRole 側に置く。
 */
public interface OrganizationAvailability {

  /**
   * 指定した組織が有効（存在し、かつ廃止されていない）かを返します。
   *
   * @param organizationId 組織ID
   * @return 有効であれば true
   */
  boolean isActive(SnowflakeId organizationId);
}
