package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * バックログ項目間の階層関係（RDRA INF-BL-06 バックログ階層）。
 *
 * <p>子は親を1つだけ持つ木構造とし、階層は最大5階層までとします（UC-BL-011 の制約事項）。
 * level は子の深さ（ルートの項目を1とする）を保持し、設定・解除のたびに
 * 影響するサブツリー分を再計算します。
 */
@Entity
@Table(schema = "undecided_ag", name = "backlog_hierarchies")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class BacklogHierarchy {

  /** 階層の最大深度（UC-BL-011 の制約事項2）。 */
  public static final int MAX_DEPTH = 5;

  /** 階層関係の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 親項目の識別子。 */
  @Column(name = "parent_item_id", nullable = false)
  protected SnowflakeId parentItemId;

  /** 子項目の識別子。 */
  @Column(name = "child_item_id", nullable = false)
  protected SnowflakeId childItemId;

  /** 階層レベル（子の深さ。ルートの項目を1とする）。 */
  @Column(nullable = false)
  protected int level;

  /** 設定日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 楽観ロック用バージョン列。 */
  @Version
  @Column(name = "version_col")
  protected Long versionCol;

  /**
   * 階層レベルを更新します（設定・解除に伴うサブツリーの再計算で使用）。
   *
   * @param level 新しい階層レベル
   */
  public void updateLevel(int level) {
    this.level = level;
  }
}
