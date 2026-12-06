package undecided.association.relationshipMgmt.orgRole.spi;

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
 * 組織基本情報を表すエンティティクラス。
 *
 * <p>このクラスは、組織の基本情報（組織名、種類、階層など）を管理します。
 */
@Entity
@Table(name = "organization", schema = SchemaRelationshipMgmt.NAME)
@Getter
public class Organization {

  /** 廃止された組織を表す状態コードです（RL-AS-ORG-08）。 */
  private static final String STATUS_INACTIVE = "INACTIVE";

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Organization() {}
  @Id
  @Column(name = "organization_id")
  private SnowflakeId organizationId;

  /** パーティーID。 */
  @Column(name = "party_id", nullable = false, unique = true)
  private SnowflakeId partyId;

  /** 組織コード（一意制約）。 */
  @Column(name = "organization_code", nullable = false, unique = true, length = 30)
  private String organizationCode;

  /** 組織名。 */
  @Column(name = "name", nullable = false, length = 100)
  private String name;

  /** 組織種類コード。 */
  @Column(name = "organization_type_code", nullable = false, length = 20)
  private String organizationTypeCode;

  /** 親組織ID（自己参照）。 */
  @Column(name = "parent_organization_id")
  private @Nullable SnowflakeId parentOrganizationId;

  /** 状態（有効/無効）。 */
  @Column(name = "status", nullable = false, length = 20)
  private String status;

  /** 有効開始日。 */
  @Column(name = "valid_from", nullable = false)
  private LocalDateTime validFrom;

  /** 有効終了日。 */
  @Column(name = "valid_to")
  private @Nullable LocalDateTime validTo;

  /**
   * 組織を作成します。
   *
   * @param organizationId 組織ID
   * @param partyId パーティーID
   * @param organizationCode 組織コード
   * @param name 組織名
   * @param organizationTypeCode 組織種類コード
   * @param parentOrganizationId 親組織ID
   * @param status 状態
   * @param validFrom 有効開始日
   */
  public Organization(
      SnowflakeId organizationId,
      SnowflakeId partyId,
      String organizationCode,
      String name,
      String organizationTypeCode,
      SnowflakeId parentOrganizationId,
      String status,
      LocalDateTime validFrom) {
    this.organizationId = organizationId;
    this.partyId = partyId;
    this.organizationCode = organizationCode;
    this.name = name;
    this.organizationTypeCode = organizationTypeCode;
    this.parentOrganizationId = parentOrganizationId;
    this.status = status;
    this.validFrom = validFrom;
  }

  /**
   * 組織が有効（廃止されていない）かを返します。
   *
   * @return 状態が INACTIVE でなければ true
   */
  public boolean isActive() {
    return !STATUS_INACTIVE.equals(status);
  }

  /**
   * 組織の基本情報を更新します。
   *
   * <p>識別項目（組織ID、パーティーID、組織コード）は変更しません。有効期間は RL-AS-ORG-05（有効開始日 ≤
   * 有効終了日）を満たす必要があります。
   *
   * @param organization 更新後の組織情報
   * @return 更新された組織インスタンス
   * @throws IllegalArgumentException 有効開始日が有効終了日より後の場合
   */
  /**
   * 組織を無効化します（UC-AS-ORG-003）。状態を INACTIVE にします。
   *
   * @return 無効化された組織インスタンス
   */
  public Organization deactivate() {
    this.status = STATUS_INACTIVE;
    return this;
  }

  /**
   * 親組織を変更します（UC-AS-ORG-011）。
   *
   * @param newParentOrganizationId 新しい親組織ID。null の場合はルート組織になります
   * @return 親組織を変更された組織インスタンス
   */
  public Organization changeParent(@Nullable SnowflakeId newParentOrganizationId) {
    this.parentOrganizationId = newParentOrganizationId;
    return this;
  }

  public Organization update(Organization organization) {
    if (organization.validTo != null && organization.validFrom.isAfter(organization.validTo)) {
      throw new IllegalArgumentException(
          "validFrom must not be after validTo: "
              + organization.validFrom
              + " > "
              + organization.validTo);
    }
    this.name = organization.name;
    this.organizationTypeCode = organization.organizationTypeCode;
    this.parentOrganizationId = organization.parentOrganizationId;
    this.status = organization.status;
    this.validFrom = organization.validFrom;
    this.validTo = organization.validTo;
    return this;
  }
}
