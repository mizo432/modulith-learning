package undecided.association.relationshipMgmt.spi.party.org;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import com.github.mizo432.shared.common.precondition.ObjectPrecondition;
import com.github.mizo432.shared.value.datetime.ValidInterval;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.association.relationshipMgmt.SchemaRelationshipMgmt;
import undecided.association.relationshipMgmt.spi.party.GovtAssignedId;
import undecided.association.relationshipMgmt.spi.party.Party;
import undecided.association.relationshipMgmt.spi.party.PartyTypeCode;
import undecided.association.relationshipMgmt.spi.party.SearchName;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 組織（法人、団体など）を表すJPAエンティティクラス。
 *
 * <p>このクラスは {@link Party} を拡張し、組織特有の属性（組織名、組織コード、組織種類、
 * 親組織、状態など）を保持します。
 */
@Table(name = "Org", schema = SchemaRelationshipMgmt.NAME)
@Entity
@Getter
public class Org extends Party {

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Org() {}

  /** 組織の正式名称。 */
  private OrgName orgName;

  /** 組織の有効期間（開始日から終了日までの範囲）。 */
  private ValidInterval validInterval;

  /** 組織コード（一意制約）。 */
  @Column(name = "org_code", unique = true, length = 30)
  private OrgCode orgCode;

  /** 組織種類コード（COMPANY, STORE, DEPARTMENTなど）。 */
  @Column(name = "org_type_code", nullable = false, length = 20)
  private OrgTypeCode orgTypeCode;

  /** 親組織ID（自己参照）。 */
  @Column(name = "parent_org_id")
  private @Nullable SnowflakeId parentOrgId;

  /** 組織の状態（ACTIVE, INACTIVEなど）。 */
  @Column(name = "status", nullable = false, length = 20)
  private OrgStatus status;

  /**
   * 組織を新規作成します。
   *
   * @param partyId パーティID
   * @param code コード
   * @param validFrom 有効開始日
   * @param orgName 組織名
   * @param orgCode 組織コード
   * @param orgTypeCode 組織種類コード
   * @param parentOrgId 親組織ID（null可）
   * @param status 状態
   * @return 新規作成されたOrgインスタンス
   */
  public static Org create(
      SnowflakeId partyId,
      String code,
      LocalDateTime validFrom,
      OrgName orgName,
      OrgCode orgCode,
      OrgTypeCode orgTypeCode,
      @Nullable SnowflakeId parentOrgId,
      OrgStatus status
  ) {
    return create(partyId, code, validFrom, orgName, orgCode, orgTypeCode, parentOrgId, status, null, null, null);
  }

  /**
   * 組織を新規作成します（オプションフィールドを含むオーバーロード）。
   *
   * <p>M4修正により、{@code validTo}、{@code govtAssignedId}、{@code searchName}を
   * {@code @Nullable}パラメータとして受け取るようになりました。
   *
   * @param partyId パーティID
   * @param code コード
   * @param validFrom 有効開始日
   * @param orgName 組織名
   * @param orgCode 組織コード
   * @param orgTypeCode 組織種類コード
   * @param parentOrgId 親組織ID（null可）
   * @param status 状態
   * @param validTo 有効終了日（null可）
   * @param govtAssignedId 政府発行識別子（null可）
   * @param searchName 検索用名称（null可）
   * @return 新規作成されたOrgインスタンス
   */
  public static Org create(
      SnowflakeId partyId,
      String code,
      LocalDateTime validFrom,
      OrgName orgName,
      OrgCode orgCode,
      OrgTypeCode orgTypeCode,
      @Nullable SnowflakeId parentOrgId,
      OrgStatus status,
      @Nullable LocalDateTime validTo,
      @Nullable GovtAssignedId govtAssignedId,
      @Nullable SearchName searchName
  ) {
    Org org = new Org();
    org.initParty(partyId, PartyTypeCode.ORG, code, validFrom, validTo, govtAssignedId, searchName);
    org.orgName = orgName;
    org.validInterval = ValidInterval.empty();
    org.orgCode = orgCode;
    org.orgTypeCode = orgTypeCode;
    org.parentOrgId = parentOrgId;
    org.status = status;
    return org;
  }

  /**
   * 組織の情報を更新します。
   *
   * <p>組織コードを変更した場合は、パーティーコードも組織コードに同期します（新規作成時に
   * パーティーコードへ組織コードの値を設定する不変条件を維持するため）。状態（status）は
   * 更新対象外です（無効化は UC-AS-PARTY-003 で行います）。
   *
   * @param orgName 組織名
   * @param orgCode 組織コード
   * @param orgTypeCode 組織種類コード
   * @param parentOrgId 親組織ID（null可）
   */
  public void update(
      OrgName orgName,
      OrgCode orgCode,
      OrgTypeCode orgTypeCode,
      @Nullable SnowflakeId parentOrgId) {
    ObjectPrecondition.checkNotNull(
        orgName, () -> new IllegalArgumentException("orgName must not be null"));
    ObjectPrecondition.checkNotNull(
        orgCode, () -> new IllegalArgumentException("orgCode must not be null"));
    ObjectPrecondition.checkNotNull(
        orgTypeCode, () -> new IllegalArgumentException("orgTypeCode must not be null"));
    this.orgName = orgName;
    this.orgCode = orgCode;
    this.code = Objects.requireNonNull(orgCode.value());
    this.orgTypeCode = orgTypeCode;
    this.parentOrgId = parentOrgId;
  }

  /**
   * 組織を無効化します。状態を無効（INACTIVE）に変更します。
   */
  public void deactivate() {
    this.status = OrgStatus.INACTIVE;
  }
}
