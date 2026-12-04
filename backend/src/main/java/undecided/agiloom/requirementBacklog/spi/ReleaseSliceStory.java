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
 * Release Slice Storyエンティティ（INF-BL-18、対応表）。
 *
 * <p>Release SliceとUser Story（バックログ項目）の関連を表します（UC-BL-023）。 1つのStoryは同じStory
 * Map内で最大1つのRelease Sliceにのみ所属します（2026-12-04の設計判断）。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "release_slice_stories",
    uniqueConstraints =
        @UniqueConstraint(columnNames = {"release_slice_id", "backlog_item_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class ReleaseSliceStory {

  /** 関連の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 属するRelease Sliceの識別子。 */
  @Column(name = "release_slice_id", nullable = false)
  protected SnowflakeId releaseSliceId;

  /** 関連するバックログ項目（User Story）の識別子。 */
  @Column(name = "backlog_item_id", nullable = false)
  protected SnowflakeId backlogItemId;

  /** 割り当て日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 別のRelease Sliceへ移動します。 */
  public void moveTo(@NonNull SnowflakeId releaseSliceId) {
    this.releaseSliceId = Objects.requireNonNull(releaseSliceId, "releaseSliceId must not be null");
  }
}
