package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Story Map Storyエンティティ（INF-BL-16、対応表）。
 *
 * <p>Story Map上のTaskとUser Story（バックログ項目）の配置・順序を表します（UC-BL-023）。
 * User Storyそのものではなく配置を管理するモデルで、StoryはProduct Backlogの項目を
 * 参照します（BR-USM-08）。1つのUser Storyを複数のTaskに関連付けられます（BR-USM-06）。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "story_map_stories",
    uniqueConstraints = @UniqueConstraint(columnNames = {"task_id", "backlog_item_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class StoryMapStory {

  /** 配置の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 属するTaskの識別子。 */
  @Column(name = "task_id", nullable = false)
  protected SnowflakeId taskId;

  /** 関連するバックログ項目（User Story）の識別子。 */
  @Column(name = "backlog_item_id", nullable = false)
  protected SnowflakeId backlogItemId;

  /** Task内での表示順序。 */
  @Column(name = "display_order", nullable = false)
  protected int displayOrder;

  /** 配置日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 別のTaskへ移動し、表示順序を設定します。 */
  public void moveTo(@NonNull SnowflakeId taskId, int displayOrder) {
    this.taskId = Objects.requireNonNull(taskId, "taskId must not be null");
    this.displayOrder = displayOrder;
  }

  /** 表示順序を変更します。 */
  public void changeDisplayOrder(int displayOrder) {
    this.displayOrder = displayOrder;
  }
}
