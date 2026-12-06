package undecided.association.relationshipMgmt.partyRole.spi.role;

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
 * ロール定義の変更履歴を表すエンティティクラスです（UC-AS-PARTY-ROLE-008）。
 *
 * <p>ロール定義に対する変更操作（登録・更新）が行われるたびに、変更時点のロール名のスナップショットとともに1件記録されます。
 */
@Entity
@Table(name = "role_change_history", schema = SchemaRelationshipMgmt.NAME)
@Getter
public class RoleChangeHistory {

  /** 変更タイプ：登録。 */
  public static final String CHANGE_TYPE_CREATE = "CREATE";

  /** 変更タイプ：更新。 */
  public static final String CHANGE_TYPE_UPDATE = "UPDATE";

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected RoleChangeHistory() {}

  /** 履歴ID。 */
  @Id
  @Column(name = "history_id")
  private SnowflakeId historyId;

  /** 対象ロールID。 */
  @Column(name = "role_id", nullable = false)
  private SnowflakeId roleId;

  /** 変更時点のロール名。 */
  @Column(name = "role_name", nullable = false, length = 50)
  private String roleName;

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
   * ロール変更履歴を作成します。
   *
   * @param historyId 履歴ID
   * @param roleId 対象ロールID
   * @param roleName 変更時点のロール名
   * @param changeType 変更タイプ
   * @param changedAt 変更日時
   * @param changedBy 変更者（従業員ID）
   * @param summary 変更内容の概要
   */
  public RoleChangeHistory(
      SnowflakeId historyId,
      SnowflakeId roleId,
      String roleName,
      String changeType,
      LocalDateTime changedAt,
      @Nullable SnowflakeId changedBy,
      @Nullable String summary) {
    this.historyId = historyId;
    this.roleId = roleId;
    this.roleName = roleName;
    this.changeType = changeType;
    this.changedAt = changedAt;
    this.changedBy = changedBy;
    this.summary = summary;
  }
}
