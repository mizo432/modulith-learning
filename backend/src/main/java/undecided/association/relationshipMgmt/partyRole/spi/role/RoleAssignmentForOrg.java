package undecided.association.relationshipMgmt.partyRole.spi.role;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.association.relationshipMgmt.spi.party.org.Org;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 組織へのロール割り当てを表すエンティティクラス。
 *
 * <p>このクラスは、組織にロールを割り当てるための関連付けを管理します。
 * 複数のロールを複数の組織に割り当てることができます。
 *
 * <p>C6修正により{@code @Setter}は削除され、{@code create()}ファクトリメソッドを使用してインスタンスを作成します。
 */
@Entity
@Table(
    name = "role_assignment_for_org",
    indexes = {
      @Index(name = "fk01_role_assignment_for_org", columnList = "role_id"),
      @Index(name = "fk02_role_assignment_for_org", columnList = "org_id")
    })
@Getter
public class RoleAssignmentForOrg {

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected RoleAssignmentForOrg() {}

  /** ロール割り当ての一意な識別子。 */
  @Id
  protected SnowflakeId roleAssignmentForOrgId;

  /** 割り当てられるロールのID。 */
  @Column(name = "role_id")
  protected SnowflakeId roleId;

  /** ロールが割り当てられる組織。 */
  @ManyToOne
  @JoinColumn(name = "org_id")
  protected @Nullable Org org;

  /**
   * 組織のロール割り当てを新規作成します。
   *
   * @param roleAssignmentForOrgId 割り当てID
   * @param roleId ロールID
   * @param org 組織エンティティ
   * @return 新規作成されたRoleAssignmentForOrgインスタンス
   */
  public static RoleAssignmentForOrg create(SnowflakeId roleAssignmentForOrgId, SnowflakeId roleId, @Nullable Org org) {
    RoleAssignmentForOrg entity = new RoleAssignmentForOrg();
    entity.roleAssignmentForOrgId = roleAssignmentForOrgId;
    entity.roleId = roleId;
    entity.org = org;
    return entity;
  }
}
