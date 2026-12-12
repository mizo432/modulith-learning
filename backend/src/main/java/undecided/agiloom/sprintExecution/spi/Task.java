package undecided.agiloom.sprintExecution.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * タスクエンティティ（INF-SP-10）。
 *
 * <p>タスクは Sprint に直接所属し、User Story（Sprint Backlog項目）がなくても存在できる（BUC-SP-06 制約1・2）。
 * 状態は {@link TaskStatus}（未着手・作業中・レビュー中・完了）で、登録時は未着手（TODO）とする。担当者は
 * {@link TaskAssignment}（INF-SP-11）で別に持つ。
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

  /** 優先順位（priority）の最小値。数値が小さいほど優先度が高く、1 が最上位（INF-SP-10）。 */
  public static final int PRIORITY_MIN = 1;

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

  /** 優先順位（任意）。数値が小さいほど優先度が高い。 */
  @Column(name = "priority")
  protected @Nullable Integer priority;

  /** 完了日時。完了へ遷移するまでは null。 */
  @Column(name = "completed_at")
  protected @Nullable LocalDateTime completedAt;

  /**
   * 関連する User Story の ID（任意、UC-SP-023）。User Story は他モジュールの概念のため ID だけで参照する。
   *
   * <p>DB の NULL は {@link SnowflakeId.SnowflakeIdConverter} により {@link SnowflakeId#EMPTY} に復元されるため、値は
   * {@link #getBacklogItemId()} で読む。
   */
  @Column(name = "backlog_item_id")
  protected @Nullable SnowflakeId backlogItemId;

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

  /**
   * Urgent タスクの状態と優先順位を更新する（UC-SP-021）。
   *
   * <p>現在と同じ状態の指定は遷移なしとして扱い、優先順位だけを更新できる。完了以外の状態から完了へ遷移したときだけ完了日時を
   * 記録し、完了済みのタスクを再度更新しても最初に完了した日時を保つ。
   *
   * @param target 更新後の状態
   * @param priority 更新後の優先順位（null で未設定に戻す）
   * @param now 更新日時
   * @throws IllegalStateException 許可されない状態遷移の場合（COND-SP-04）
   */
  public void update(
      @NonNull TaskStatus target, @Nullable Integer priority, @NonNull LocalDateTime now) {
    if (status != target) {
      if (!status.canTransitionTo(target)) {
        throw new IllegalStateException("Invalid status transition: " + status + " -> " + target);
      }
      if (target == TaskStatus.DONE) {
        this.completedAt = now;
      }
      this.status = target;
    }
    this.priority = priority;
    this.updatedAt = now;
  }

  /**
   * 関連する User Story の ID を返す。関連がない場合は null（DB から復元した未設定値 {@link SnowflakeId#EMPTY} も null とする）。
   */
  public @Nullable SnowflakeId getBacklogItemId() {
    return backlogItemId == null || backlogItemId.isEmpty() ? null : backlogItemId;
  }

  /**
   * User Story と関連付ける（UC-SP-023）。別の User Story に関連済みの場合は置き換える。
   *
   * @param backlogItemId 関連付ける User Story の ID
   * @param now 更新日時
   * @throws IllegalStateException 同じ User Story に関連済みの場合
   */
  public void linkUserStory(@NonNull SnowflakeId backlogItemId, @NonNull LocalDateTime now) {
    if (Objects.equals(backlogItemId, getBacklogItemId())) {
      throw new IllegalStateException(
          "Task is already linked to the user story: " + backlogItemId.value());
    }
    this.backlogItemId = backlogItemId;
    this.updatedAt = now;
  }

  /**
   * User Story との関連を解除する（UC-SP-023）。
   *
   * @param now 更新日時
   * @throws IllegalStateException User Story と関連していない場合
   */
  public void unlinkUserStory(@NonNull LocalDateTime now) {
    if (getBacklogItemId() == null) {
      throw new IllegalStateException("Task is not linked to any user story");
    }
    this.backlogItemId = null;
    this.updatedAt = now;
  }

  /** 種類が Urgent タスクかを返す。 */
  public boolean isUrgent() {
    return taskType == TaskType.URGENT;
  }

  /**
   * 指定したスプリントに所属する、論理削除されていない Urgent タスクかを返す。
   *
   * <p>Urgent タスクの更新（UC-SP-021）と参照（UC-SP-022）は、これを満たさないタスクを「存在しない」として扱う。
   *
   * @param sprintId 対象スプリントのID
   * @return 未削除で、指定したスプリントに所属し、種類が URGENT の場合 true
   */
  public boolean isActiveUrgentOf(@NonNull SnowflakeId sprintId) {
    return isActiveOf(sprintId) && isUrgent();
  }

  /**
   * 指定したスプリントに所属する、論理削除されていないタスクかを返す（種類は問わない）。
   *
   * <p>User Story との関連の設定・解除（UC-SP-023）は、これを満たさないタスクを「存在しない」として扱う。
   *
   * @param sprintId 対象スプリントのID
   * @return 未削除で、指定したスプリントに所属する場合 true
   */
  public boolean isActiveOf(@NonNull SnowflakeId sprintId) {
    return deletedAt == null && this.sprintId.equals(sprintId);
  }
}
