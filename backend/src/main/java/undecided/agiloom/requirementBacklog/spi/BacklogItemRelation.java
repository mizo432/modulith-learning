package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログアイテム間の関連付け（RDRA INF-BL-07 項目関連付け、UC-BL-021）。
 *
 * <p>関連は記録専用であり、依存種別であっても着手制御は行いません。着手制御を持つ依存関係は {@link
 * BacklogItemDependency} が担い、本関連付けとは併存します（Issue #825、案A）。
 */
@Entity
@Table(schema = "undecided_ag", name = "backlog_item_relations")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class BacklogItemRelation {

  /** 関連付けの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 関連元のバックログアイテムID。 */
  @Column(name = "source_item_id", nullable = false)
  protected SnowflakeId sourceItemId;

  /** 関連先のバックログアイテムID。 */
  @Column(name = "target_item_id", nullable = false)
  protected SnowflakeId targetItemId;

  /** 関連種別（類似／参照／依存）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "relation_type", nullable = false)
  protected BacklogItemRelationType relationType;

  /** 関連の説明（任意）。 */
  @Column(name = "description")
  protected String description;

  /** 関連を設定した従業員ID。 */
  @Column(name = "created_by", nullable = false)
  protected SnowflakeId createdBy;

  /** 設定日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 楽観ロック用バージョン列。 */
  @Version
  @Column(name = "version_col")
  protected Long versionCol;
}
