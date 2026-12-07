package undecided.association.relationshipMgmt.partyRole.spi.role;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員へのロール割り当てを表すエンティティクラス。
 *
 * <p>このクラスは、従業員にロールを割り当てるための関連付けを管理します。
 * 複数のロールを複数の従業員に割り当てることができます。
 *
 * <p>C6修正により{@code @Setter}は削除され、{@code create()}ファクトリメソッドを使用してインスタンスを作成します。
 */
@Entity
@Table(
    name = "role_assignment_for_emp",
    indexes = {
      @Index(name = "fk01_role_assignment_for_emp", columnList = "role_id"),
      @Index(name = "fk02_role_assignment_for_emp", columnList = "employee_id")
    })
@Getter
public class RoleAssignmentForEmp {

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected RoleAssignmentForEmp() {}

  /** ロール割り当ての一意な識別子。 */
  @Id
  protected SnowflakeId roleAssignmentForEmpId;

  /** 割り当てられるロール。 */
  @ManyToOne
  @JoinColumn(name = "role_id")
  protected Role role;

  /** ロールが割り当てられる従業員のID。 */
  @Column(name = "employee_id")
  protected SnowflakeId employeeId;

  /**
   * 従業員のロール割り当てを新規作成します。
   *
   * @param roleAssignmentForEmpId 割り当てID
   * @param role ロール
   * @param employeeId 従業員ID
   * @return 新規作成されたRoleAssignmentForEmpインスタンス
   */
  public static RoleAssignmentForEmp create(SnowflakeId roleAssignmentForEmpId, Role role, SnowflakeId employeeId) {
    RoleAssignmentForEmp entity = new RoleAssignmentForEmp();
    entity.roleAssignmentForEmpId = roleAssignmentForEmpId;
    entity.role = role;
    entity.employeeId = employeeId;
    return entity;
  }
}
