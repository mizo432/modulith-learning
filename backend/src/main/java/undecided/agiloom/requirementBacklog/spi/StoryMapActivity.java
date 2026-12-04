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
 * Story Map Activityエンティティ（INF-BL-14）。
 *
 * <p>Story Map上のユーザーの大きな活動を表します（UC-BL-023）。
 * personaIdはPersonaのマスタが未実装のため値の保持のみとし、検証はしません（設定は #1128）。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(schema = "undecided_ag", name = "story_map_activities")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class StoryMapActivity {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected StoryMapActivity() {}

  /** Activity名の最大長。 */
  public static final int NAME_MAX_LENGTH = 255;

  /** 説明の最大長。 */
  public static final int DESCRIPTION_MAX_LENGTH = 1000;

  /** Activityの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 属するStory Mapの識別子。 */
  @Column(name = "story_map_id", nullable = false)
  protected SnowflakeId storyMapId;

  /** Activity名（必須、最大255文字）。 */
  @Column(nullable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** Activityの詳細説明（任意、最大1000文字）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String description;

  /** 対象Personaの識別子（任意）。 */
  @Column(name = "persona_id")
  protected @Nullable SnowflakeId personaId;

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
   * Activityをビルダーパターンで構築します。
   *
   * <p>ビルダーの {@code build()} 時に {@code createdAt}・{@code updatedAt} が未設定の場合は例外をスローします。
   */
  @Builder(builderMethodName = "builder")
  private static StoryMapActivity build(
      SnowflakeId id,
      SnowflakeId storyMapId,
      String name,
      @Nullable String description,
      @Nullable SnowflakeId personaId,
      int displayOrder,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
    StoryMapActivity activity = new StoryMapActivity();
    activity.id = id;
    activity.storyMapId = storyMapId;
    activity.name = name;
    activity.description = description;
    activity.personaId = personaId;
    activity.displayOrder = displayOrder;
    activity.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    activity.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    return activity;
  }

  /** 名称・説明・Personaを更新します。 */
  public void update(
      @NonNull String name,
      @Nullable String description,
      @Nullable SnowflakeId personaId,
      @NonNull LocalDateTime now) {
    this.name = name;
    this.description = description;
    this.personaId = personaId;
    this.updatedAt = now;
  }

  /** 表示順序を変更します。 */
  public void changeDisplayOrder(int displayOrder, @NonNull LocalDateTime now) {
    this.displayOrder = displayOrder;
    this.updatedAt = now;
  }
}
