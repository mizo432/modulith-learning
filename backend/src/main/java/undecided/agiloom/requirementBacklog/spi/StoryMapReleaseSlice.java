package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Story Map Release Sliceエンティティ（INF-BL-17）。
 *
 * <p>Story Map上のリリース単位のスライスを表します（UC-BL-023）。 計画候補であり、正式なRelease
 * Scopeとは区別します（BR-USM-11）。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(schema = "undecided_ag", name = "story_map_release_slices")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class StoryMapReleaseSlice {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected StoryMapReleaseSlice() {}

  /** Slice名の最大長。 */
  public static final int NAME_MAX_LENGTH = 200;

  /** 説明の最大長。 */
  public static final int DESCRIPTION_MAX_LENGTH = 1000;

  /** Release Sliceの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 属するStory Mapの識別子。 */
  @Column(name = "story_map_id", nullable = false)
  protected SnowflakeId storyMapId;

  /** スライス名（必須、最大200文字）。 */
  @Column(nullable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** 提供価値の説明（任意、最大1000文字）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String description;

  /** 表示順序。 */
  @Column(name = "display_order", nullable = false)
  protected int displayOrder;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 楽観ロック用のバージョン番号。JPAが管理するフィールドであり、ビルダーでは設定しない。 */
  @Version
  @Column(name = "version")
  protected @Nullable Integer version;

  /**
   * Release Sliceをビルダーパターンで構築します。
   *
   * <p>ビルダーの {@code build()} 時に {@code createdAt}・{@code updatedAt} が未設定の場合は例外をスローします。
   */
  @Builder(builderMethodName = "builder")
  private static StoryMapReleaseSlice build(
      SnowflakeId id,
      SnowflakeId storyMapId,
      String name,
      @Nullable String description,
      int displayOrder,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
    StoryMapReleaseSlice slice = new StoryMapReleaseSlice();
    slice.id = id;
    slice.storyMapId = storyMapId;
    slice.name = name;
    slice.description = description;
    slice.displayOrder = displayOrder;
    slice.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    slice.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    return slice;
  }

  /** 名称・説明を更新します。 */
  public void update(
      @NonNull String name, @Nullable String description, @NonNull LocalDateTime now) {
    this.name = name;
    this.description = description;
    this.updatedAt = now;
  }

  /** 表示順序を変更します。 */
  public void changeDisplayOrder(int displayOrder, @NonNull LocalDateTime now) {
    this.displayOrder = displayOrder;
    this.updatedAt = now;
  }
}
