package undecided.agiloom.sprintExecution.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * タスク割り当てエンティティ（INF-SP-11）。タスクと担当者（従業員）の対応を1行で表す。
 *
 * <p>行は追加と削除だけで更新しないため、楽観ロックの version は持たない。同じタスクの割り当ての同時更新は、
 * タスク（{@link Task}）の version で防ぐ。
 */
@Entity
@Table(schema = "undecided_ag", name = "task_assignments")
@Getter
@Builder(access = AccessLevel.PRIVATE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class TaskAssignment {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected TaskAssignment() {}

  /** 割り当ての一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 割り当て先のタスクのID。 */
  @Column(name = "task_id", nullable = false)
  protected SnowflakeId taskId;

  /** 担当者（従業員）のID。 */
  @Column(name = "employee_id", nullable = false)
  protected SnowflakeId employeeId;

  /** 割り当て日時。 */
  @Column(name = "assigned_at", nullable = false)
  protected LocalDateTime assignedAt;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * タスクに担当者を割り当てる（UC-SP-021）。
   *
   * @param id 割り当てID
   * @param taskId タスクID
   * @param employeeId 担当者（従業員）のID
   * @param now 割り当て日時
   * @return 作成した割り当て
   */
  public static TaskAssignment assign(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId taskId,
      @NonNull SnowflakeId employeeId,
      @NonNull LocalDateTime now) {
    return TaskAssignment.builder()
        .id(id)
        .taskId(taskId)
        .employeeId(employeeId)
        .assignedAt(now)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }
}
