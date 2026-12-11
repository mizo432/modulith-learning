package undecided.agiloom.sprintExecution.spi;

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
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * タスクエンティティ（INF-SP-10）。
 *
 * <p>タスクは Sprint に直接所属し、User Story（Sprint Backlog項目）がなくても存在できる（BUC-SP-06 制約1・2）。
 * 状態は {@link TaskStatus}（未着手・作業中・レビュー中・完了）で、登録時は未着手（TODO）とする。
 */
@Entity
@Table(schema = "undecided_ag", name = "tasks")
@Getter
@Builder(access = AccessLevel.PRIVATE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Task {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Task() {}

  /** タイトル（title）の最大文字数。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 説明（description）の最大文字数。 */
  public static final int DESCRIPTION_MAX_LENGTH = 2000;

  /** タスク種類（task_type）コード値の最大文字数。 */
  public static final int TASK_TYPE_MAX_LENGTH = 20;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** タスクの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 所属するSprintのID。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** タスクのタイトル。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** タスクの説明（任意）。 */
  @Column(length = DESCRIPTION_MAX_LENGTH)
  protected @Nullable String description;

  /** タスク種類（INF-SP-12）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "task_type", nullable = false, length = TASK_TYPE_MAX_LENGTH)
  protected TaskType taskType;

  /** タスクの状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected TaskStatus status;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 論理削除日時。nullの場合は未削除です。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

  /**
   * Urgent タスクを登録する（UC-SP-020）。種類は URGENT、状態は未着手（TODO）とする。
   *
   * @param id タスクID
   * @param sprintId 所属する Sprint の ID
   * @param title タイトル
   * @param description 説明（任意）
   * @param now 登録日時
   * @return 登録した Urgent タスク
   */
  public static Task registerUrgent(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId sprintId,
      @NonNull String title,
      @Nullable String description,
      @NonNull LocalDateTime now) {
    return Task.builder()
        .id(id)
        .sprintId(sprintId)
        .title(title)
        .description(description)
        .taskType(TaskType.URGENT)
        .status(TaskStatus.TODO)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }
}
