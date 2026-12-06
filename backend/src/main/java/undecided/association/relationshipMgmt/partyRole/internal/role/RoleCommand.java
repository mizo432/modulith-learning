package undecided.association.relationshipMgmt.partyRole.internal.role;

import undecided.association.relationshipMgmt.partyRole.spi.role.Role;

/** ロール定義の変更（Command）を担当するインターフェースです。 */
public interface RoleCommand {

  /**
   * ロール定義を登録します（UC-AS-PARTY-ROLE-001）。
   *
   * @param role 登録するロール定義
   */
  void insert(Role role);
}
