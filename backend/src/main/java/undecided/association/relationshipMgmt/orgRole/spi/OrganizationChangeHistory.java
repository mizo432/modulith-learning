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
 * 組織の変更履歴を表すエンティティクラスです（UC-AS-ORG-013）。
 *
 * <p>組織に対する変更操作（更新・無効化・階層変更）が行われるたびに、変更時点の組織名のスナップショットとともに1件記録されます。
 */
@Entity
@Table(name = "organization_change_history", schema = SchemaRelationshipMgmt.NAME)
@Getter
public class OrganizationChangeHistory {

  /** 変更タイプ：登録。 */
  public static final String CHANGE_TYPE_CREATE = "CREATE";

  /** 変更タイプ：更新。 */
  public static final String CHANGE_TYPE_UPDATE = "UPDATE";

  /** 変更タイプ：無効化。 */
  public static final String CHANGE_TYPE_DEACTIVATE = "DEACTIVATE";

  /** 変更タイプ：階層変更。 */
  public static final String CHANGE_TYPE_HIERARCHY_CHANGE = "HIERARCHY_CHANGE";

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected OrganizationChangeHistory() {}

  /** 履歴ID。 */
  @Id
  @Column(name = "history_id")
  private SnowflakeId historyId;

  /** 対象組織ID。 */
  @Column(name = "organization_id", nullable = false)
  private SnowflakeId organizationId;

  /** 変更時点の組織名。 */
  @Column(name = "organization_name", nullable = false, length = 100)
  private String organizationName;

  /** 変更タイプ。 */
  @Column(name = "change_type", nullable = false, length = 20)
  private String changeType;

  /** 変更日時。 */
  @Column(name = "changed_at", nullable = false)
  private LocalDateTime changedAt;

  /** 変更者（従業員ID）。変更操作に実行者情報が無いため、当面は記録しません。 */
  @Column(name = "changed_by")
  private @Nullable SnowflakeId changedBy;

  /** 変更内容の概要。 */
  @Column(name = "summary", length = 500)
  private @Nullable String summary;

  /**
   * 組織変更履歴を作成します。
   *
   * @param historyId 履歴ID
   * @param organizationId 対象組織ID
   * @param organizationName 変更時点の組織名
   * @param changeType 変更タイプ
   * @param changedAt 変更日時
   * @param changedBy 変更者（従業員ID）
   * @param summary 変更内容の概要
   */
  public OrganizationChangeHistory(
      SnowflakeId historyId,
      SnowflakeId organizationId,
      String organizationName,
      String changeType,
      LocalDateTime changedAt,
      @Nullable SnowflakeId changedBy,
      @Nullable String summary) {
    this.historyId = historyId;
    this.organizationId = organizationId;
    this.organizationName = organizationName;
    this.changeType = changeType;
    this.changedAt = changedAt;
    this.changedBy = changedBy;
    this.summary = summary;
  }
}
