package undecided.association.relationshipMgmt.partyRole.internal.role;

import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.supporting.snowflake.SnowflakeId;

/** ロール定義の変更（Command）を担当するインターフェースです。 */
public interface RoleCommand {

  /**
   * ロール定義を登録します（UC-AS-PARTY-ROLE-001）。
   *
   * @param role 登録するロール定義
   */
  void insert(Role role);

  /**
   * ロール定義を更新します。
   *
   * @param roleId 更新対象のロールID
   * @param role 更新後のロール定義
   */
  void update(SnowflakeId roleId, Role role);
}
