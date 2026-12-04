package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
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
 * Story Map変更履歴エンティティ（INF-BL-21）。
 *
 * <p>Story Mapへの変更をイベントとして記録し、変更の追跡・監査に使います（UC-BL-023 基本フロー10、
 * BR-USM-12）。記録専用で、更新はしません。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(schema = "undecided_ag", name = "story_map_change_histories")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class StoryMapChangeHistory {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected StoryMapChangeHistory() {}

  /** 変更内容の最大長。 */
  public static final int CONTENT_MAX_LENGTH = 2000;

  /** 変更履歴の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 属するStory Mapの識別子。 */
  @Column(name = "story_map_id", nullable = false)
  protected SnowflakeId storyMapId;

  /** 変更タイプ。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "change_type", nullable = false, length = 20)
  protected StoryMapChangeType changeType;

  /** 変更対象のエンティティ種別（StoryMapChangeTarget の列挙名）。 */
  @Column(name = "target_entity", length = 50)
  protected @Nullable String targetEntity;

  /** 変更対象の識別子。 */
  @Column(name = "target_id")
  protected @Nullable SnowflakeId targetId;

  /** 変更内容の詳細（最大2000文字）。 */
  @Column(name = "change_content", length = CONTENT_MAX_LENGTH)
  protected @Nullable String changeContent;

  /** 変更者の識別子。 */
  @Column(name = "changed_by_id", nullable = false)
  protected SnowflakeId changedById;

  /** 変更日時。 */
  @Column(name = "changed_at", nullable = false, updatable = false)
  protected LocalDateTime changedAt;

  /**
   * 変更履歴をビルダーパターンで構築します。
   *
   * <p>ビルダーの {@code build()} 時に {@code changedAt} が未設定の場合は例外をスローします。
   */
  @Builder(builderMethodName = "builder")
  private static StoryMapChangeHistory build(
      SnowflakeId id,
      SnowflakeId storyMapId,
      StoryMapChangeType changeType,
      @Nullable String targetEntity,
      @Nullable SnowflakeId targetId,
      @Nullable String changeContent,
      SnowflakeId changedById,
      @NonNull LocalDateTime changedAt) {
    return new StoryMapChangeHistory(
        id,
        storyMapId,
        changeType,
        targetEntity,
        targetId,
        changeContent,
        changedById,
        Objects.requireNonNull(changedAt));
  }
}
