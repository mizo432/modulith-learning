package undecided.association.relationshipMgmt.personRole.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.association.relationshipMgmt.SchemaRelationshipMgmt;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 所属対応表を表すエンティティクラス。
 *
 * <p>このクラスは、従業員と組織の所属関係を管理します。
 */
@Entity
@Table(name = "affiliation", schema = SchemaRelationshipMgmt.NAME)
@Getter
public class Affiliation {

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Affiliation() {}
  @Id
  @Column(name = "affiliation_id")
  private SnowflakeId affiliationId;

  /** 従業員ID。 */
  @Column(name = "employee_id", nullable = false)
  private SnowflakeId employeeId;

  /** 組織ID。 */
  @Column(name = "organization_id", nullable = false)
  private SnowflakeId organizationId;

  /** 役職。 */
  @Column(name = "position", length = 50)
  private @Nullable String position;

  /** 主所属フラグ。 */
  @Column(name = "is_primary", nullable = false)
  private boolean isPrimary;

  /** 有効開始日。 */
  @Column(name = "valid_from", nullable = false)
  private LocalDateTime validFrom;

  /** 有効終了日。 */
  @Column(name = "valid_to")
  private @Nullable LocalDateTime validTo;

  /**
   * 所属関係を作成します。
   *
   * @param affiliationId 所属ID
   * @param employeeId 従業員ID
   * @param organizationId 組織ID
   * @param position 役職
   * @param isPrimary 主所属フラグ
   * @param validFrom 有効開始日
   * @param validTo 有効終了日
   */
  public Affiliation(
      SnowflakeId affiliationId,
      SnowflakeId employeeId,
      SnowflakeId organizationId,
      String position,
      boolean isPrimary,
      LocalDateTime validFrom,
      LocalDateTime validTo) {
    this.affiliationId = affiliationId;
    this.employeeId = employeeId;
    this.organizationId = organizationId;
    this.position = position;
    this.isPrimary = isPrimary;
    this.validFrom = validFrom;
    this.validTo = validTo;
  }

  /**
   * 終了日の無い主所属を開始します（UC-AS-PERSON-007）。
   *
   * @param affiliationId 所属ID
   * @param employeeId 従業員ID
   * @param organizationId 組織ID（部署も組織として扱う）
   * @param position 役職
   * @param validFrom 有効開始日時
   * @return 作成された主所属
   */
  public static Affiliation startPrimary(
      SnowflakeId affiliationId,
      SnowflakeId employeeId,
      SnowflakeId organizationId,
      @Nullable String position,
      LocalDateTime validFrom) {
    Affiliation affiliation = new Affiliation();
    affiliation.affiliationId = affiliationId;
    affiliation.employeeId = employeeId;
    affiliation.organizationId = organizationId;
    affiliation.position = position;
    affiliation.isPrimary = true;
    affiliation.validFrom = validFrom;
    affiliation.validTo = null;
    return affiliation;
  }

  /**
   * 指定日時にこの所属が有効かを返します。
   *
   * @param at 判定する日時
   * @return 有効開始日時 ≤ at かつ（有効終了日時が無い、または at < 有効終了日時）であれば true
   */
  public boolean isEffectiveAt(LocalDateTime at) {
    return !validFrom.isAfter(at) && (validTo == null || at.isBefore(validTo));
  }

  /**
   * 所属を指定日時で終了します（UC-AS-PERSON-007）。
   *
   * @param validTo 有効終了日時
   * @throws IllegalStateException 有効終了日時が有効開始日時より前の場合（RL-AS-PERSON-04）
   */
  public void closeAt(LocalDateTime validTo) {
    if (validTo.isBefore(validFrom)) {
      throw new IllegalStateException(
          "validTo must not be before validFrom: " + validTo + " < " + validFrom);
    }
    this.validTo = validTo;
  }
}
