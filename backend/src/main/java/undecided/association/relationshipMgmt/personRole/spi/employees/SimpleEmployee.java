package undecided.association.relationshipMgmt.personRole.spi.employees;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import com.github.mizo432.shared.common.precondition.ObjectPrecondition;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * シンプルな従業員エンティティ。
 *
 * <p>従業員番号、検索用名称、氏名などを管理します。{@link Employee}と比較してシンプルな構造を持っており、
 * 基本的な従業員情報のみを保持します。
 *
 * <p>C6修正により{@code @Setter}は削除され、{@code create()}ファクトリメソッドを使用してインスタンスを作成します。
 */
@Entity
@Table(name = "employees", schema = "relationship_mgmt")
@Getter
public class SimpleEmployee {

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SimpleEmployee() {}

  /** 従業員の一意な識別子（Snowflake ID）。 */
  @Id
  protected SnowflakeId employeeId;

  /** 従業員番号。組織内での一意な識別子として使用されます。 */
  @Embedded
  @AttributeOverrides(
      @AttributeOverride(
          name = "value",
          column = @Column(name = "employee_no", nullable = false, length = 10)))
  protected EmployeeNo employeeNo;

  /** 検索用名称。従業員の検索や表示に使用されます。 */
  @Embedded
  @AttributeOverrides(
      @AttributeOverride(
          name = "value",
          column = @Column(name = "search_name", nullable = false, length = 50)))
  protected SearchName searchName;

  /** 従業員の氏名。公式な文書や識別に使用されます。 */
  @Embedded
  @AttributeOverrides(
      @AttributeOverride(
          name = "value",
          column = @Column(name = "full_name", nullable = false, length = 255)))
  protected FullName fullName;

  /** 関連するPersonのパーティID。メールアドレス解決のために使用されます。 */
  @Column(name = "party_id")
  protected @Nullable SnowflakeId partyId;

  /** 従業員の状態（有効／無効）。無効は退社処理済みを表します（UC-AS-PERSON-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = EmployeeStatus.MAX_LENGTH)
  protected EmployeeStatus status = EmployeeStatus.ACTIVE;

  /**
   * 従業員を新規作成します。
   *
   * @param employeeId 従業員ID
   * @param employeeNo 従業員番号
   * @param searchName 検索用名称
   * @param fullName 氏名
   * @param partyId 関連するPersonのパーティID（null可）
   * @return 新規作成されたSimpleEmployeeインスタンス
   */
  public static SimpleEmployee create(
      SnowflakeId employeeId,
      EmployeeNo employeeNo,
      SearchName searchName,
      FullName fullName,
      @Nullable SnowflakeId partyId
  ) {
    SimpleEmployee employee = new SimpleEmployee();
    employee.employeeId = employeeId;
    employee.employeeNo = employeeNo;
    employee.searchName = searchName;
    employee.fullName = fullName;
    employee.partyId = partyId;
    employee.status = EmployeeStatus.ACTIVE;
    return employee;
  }

  /**
   * 従業員情報を更新します。
   *
   * @param employeeNo 従業員番号
   * @param searchName 検索用名称
   * @param fullName 氏名
   * @param partyId 関連するPersonのパーティID（null可）
   */
  public void update(EmployeeNo employeeNo, SearchName searchName, FullName fullName, @Nullable SnowflakeId partyId) {
    ObjectPrecondition.checkNotNull(employeeNo, () -> new IllegalArgumentException("employeeNo must not be null"));
    ObjectPrecondition.checkNotNull(searchName, () -> new IllegalArgumentException("searchName must not be null"));
    ObjectPrecondition.checkNotNull(fullName, () -> new IllegalArgumentException("fullName must not be null"));
    this.employeeNo = employeeNo;
    this.searchName = searchName;
    this.fullName = fullName;
    this.partyId = partyId;
  }

  /**
   * 従業員が有効（在籍中）かどうかを返します。
   *
   * @return 有効な場合は true
   */
  public boolean isActive() {
    return status == EmployeeStatus.ACTIVE;
  }

  /**
   * 従業員を無効化（退社処理）します（UC-AS-PERSON-003、TR-AS-PERSON-02）。
   *
   * @throws IllegalStateException 既に無効な場合
   */
  public void invalidate() {
    if (status == EmployeeStatus.INACTIVE) {
      throw new IllegalStateException("Employee is already inactive: " + employeeId);
    }
    this.status = EmployeeStatus.INACTIVE;
  }
}
