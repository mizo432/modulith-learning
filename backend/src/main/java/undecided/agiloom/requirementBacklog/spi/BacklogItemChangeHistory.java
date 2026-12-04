package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ項目の変更履歴（UC-BL-020）。
 *
 * <p>ステータス変更とスプリント割当変更のイベントから記録する、追記専用の履歴です。
 * Issue #572 では履歴を Spring Modulith の JDBC イベント発行ログで担保する決定でしたが、
 * ステータス変更イベントにはリスナーが無く履歴が残らないため、本テーブルで担保する方式へ
 * 変更しました（Issue #824、2026-12-01 ユーザー決定）。
 */
@Entity
@Table(schema = "undecided_ag", name = "backlog_item_change_histories")
@Getter
public class BacklogItemChangeHistory {

  @Id private SnowflakeId id;

  @Column(name = "backlog_item_id", nullable = false)
  private SnowflakeId backlogItemId;

  @Enumerated(EnumType.STRING)
  @Column(name = "change_type", nullable = false, length = 32)
  private BacklogItemChangeType changeType;

  @Enumerated(EnumType.STRING)
  @Column(name = "from_status", length = 32)
  private @Nullable BacklogItemStatus fromStatus;

  @Enumerated(EnumType.STRING)
  @Column(name = "to_status", length = 32)
  private @Nullable BacklogItemStatus toStatus;

  @Column(name = "previous_sprint_id")
  private @Nullable SnowflakeId previousSprintId;

  @Column(name = "sprint_id")
  private @Nullable SnowflakeId sprintId;

  @Column(name = "actor_employee_id", nullable = false)
  private SnowflakeId actorEmployeeId;

  @Column(name = "occurred_at", nullable = false)
  private LocalDateTime occurredAt;

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected BacklogItemChangeHistory() {}

  @Builder(builderMethodName = "builder")
  private static BacklogItemChangeHistory build(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId backlogItemId,
      @NonNull BacklogItemChangeType changeType,
      @Nullable BacklogItemStatus fromStatus,
      @Nullable BacklogItemStatus toStatus,
      @Nullable SnowflakeId previousSprintId,
      @Nullable SnowflakeId sprintId,
      @NonNull SnowflakeId actorEmployeeId,
      @NonNull LocalDateTime occurredAt) {
    BacklogItemChangeHistory history = new BacklogItemChangeHistory();
    history.id = id;
    history.backlogItemId = backlogItemId;
    history.changeType = changeType;
    history.fromStatus = fromStatus;
    history.toStatus = toStatus;
    history.previousSprintId = previousSprintId;
    history.sprintId = sprintId;
    history.actorEmployeeId = actorEmployeeId;
    history.occurredAt = Objects.requireNonNull(occurredAt);
    return history;
  }
}
