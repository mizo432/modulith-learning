package undecided.association.relationshipMgmt.personRole.spi.employees;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;
import com.github.mizo432.shared.converter.EncryptedStringConverter;

/**
 * 従業員エンティティ。
 *
 * <p>従業員の氏名、有効期間などを管理します。氏名は{@link EncryptedStringConverter}を使用して暗号化して保存されます。
 *
 * <p>C6修正により{@code @Setter}は削除され、{@code create()}ファクトリメソッドを使用してインスタンスを作成します。
 */
@Entity(name = "TestEmployee")
@Table(name = "employees")
@Getter
public class Employee {

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Employee() {}

  /** 従業員の一意な識別子。 */
  @Id
  protected SnowflakeId employeeId;

  /** 従業員の姓。暗号化して保存されます。 */
  @Column(nullable = false)
  @Convert(converter = EncryptedStringConverter.class)
  protected String lastName;

  /** 従業員の名。暗号化して保存されます。 */
  @Column(nullable = false)
  @Convert(converter = EncryptedStringConverter.class)
  protected String firstName;

  /** 従業員の有効開始日。この日時から従業員が有効となります。 */
  @Column(nullable = false)
  protected LocalDateTime validFrom;

  /** 従業員の有効終了日。この日時まで従業員が有効となります。nullの場合は現在も有効です。 */
  protected @Nullable LocalDateTime validTo;

  /**
   * 従業員を新規作成します。
   *
   * @param employeeId 従業員ID
   * @param lastName 姓
   * @param firstName 名
   * @param validFrom 有効開始日
   * @param validTo 有効終了日
   * @return 新規作成されたEmployeeインスタンス
   */
  public static Employee create(
      SnowflakeId employeeId,
      String lastName,
      String firstName,
      LocalDateTime validFrom,
      @Nullable LocalDateTime validTo
  ) {
    Employee employee = new Employee();
    employee.employeeId = employeeId;
    employee.lastName = lastName;
    employee.firstName = firstName;
    employee.validFrom = validFrom;
    employee.validTo = validTo;
    return employee;
  }
}
