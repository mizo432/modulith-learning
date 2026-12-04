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
 * Story Map Taskエンティティ（INF-BL-15）。
 *
 * <p>Activityを構成する具体的なユーザー行動を表します（UC-BL-023）。
 * Sprint Planningで利用する開発Taskとは別モデルです。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(schema = "undecided_ag", name = "story_map_tasks")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class StoryMapTask {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected StoryMapTask() {}

  /** Task名の最大長。 */
  public static final int NAME_MAX_LENGTH = 500;

  /** 説明・期待結果・Pain Point・Opportunityの最大長。 */
  public static final int TEXT_MAX_LENGTH = 1000;

  /** Taskの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 属するActivityの識別子。 */
  @Column(name = "activity_id", nullable = false)
  protected SnowflakeId activityId;

  /** Task名（必須、最大500文字）。 */
  @Column(nullable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** Taskの詳細説明（任意、最大1000文字）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String description;

  /** ユーザーの期待する結果（任意、最大1000文字）。 */
  @Column(name = "expected_outcome", columnDefinition = "TEXT")
  protected @Nullable String expectedOutcome;

  /** 関連するPain Point（任意、最大1000文字）。 */
  @Column(name = "pain_point", columnDefinition = "TEXT")
  protected @Nullable String painPoint;

  /** 関連するOpportunity（任意、最大1000文字）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String opportunity;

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
   * Taskをビルダーパターンで構築します。
   *
   * <p>ビルダーの {@code build()} 時に {@code createdAt}・{@code updatedAt} が未設定の場合は例外をスローします。
   */
  @Builder(builderMethodName = "builder")
  private static StoryMapTask build(
      SnowflakeId id,
      SnowflakeId activityId,
      String name,
      @Nullable String description,
      @Nullable String expectedOutcome,
      @Nullable String painPoint,
      @Nullable String opportunity,
      int displayOrder,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
    StoryMapTask task = new StoryMapTask();
    task.id = id;
    task.activityId = activityId;
    task.name = name;
    task.description = description;
    task.expectedOutcome = expectedOutcome;
    task.painPoint = painPoint;
    task.opportunity = opportunity;
    task.displayOrder = displayOrder;
    task.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    task.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    return task;
  }

  /** 名称・説明・期待結果・Pain Point・Opportunityを更新します。 */
  public void update(
      @NonNull String name,
      @Nullable String description,
      @Nullable String expectedOutcome,
      @Nullable String painPoint,
      @Nullable String opportunity,
      @NonNull LocalDateTime now) {
    this.name = name;
    this.description = description;
    this.expectedOutcome = expectedOutcome;
    this.painPoint = painPoint;
    this.opportunity = opportunity;
    this.updatedAt = now;
  }

  /** 別のActivityへ移動し、表示順序を設定します。 */
  public void moveTo(@NonNull SnowflakeId activityId, int displayOrder, @NonNull LocalDateTime now) {
    this.activityId = activityId;
    this.displayOrder = displayOrder;
    this.updatedAt = now;
  }

  /** 表示順序を変更します。 */
  public void changeDisplayOrder(int displayOrder, @NonNull LocalDateTime now) {
    this.displayOrder = displayOrder;
    this.updatedAt = now;
  }
}
