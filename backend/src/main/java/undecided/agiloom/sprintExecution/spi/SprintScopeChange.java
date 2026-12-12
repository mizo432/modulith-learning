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
 * Sprint Scope Change エンティティ（INF-SP-13、UC-SP-024）。
 *
 * <p>Urgent タスクの追加・削除による Sprint 範囲の変更を1件の記録として持つ（BUC-SP-06 制約3）。記録は作成後に変更しない。
 */
@Entity
@Table(schema = "undecided_ag", name = "sprint_scope_changes")
@Getter
@Builder(access = AccessLevel.PRIVATE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SprintScopeChange {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SprintScopeChange() {}

  /** 変更種別（change_type）コード値の最大文字数。 */
  public static final int CHANGE_TYPE_MAX_LENGTH = 20;

  /** 理由（reason）の最大文字数。 */
  public static final int REASON_MAX_LENGTH = 1000;

  /** 記録の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 対象SprintのID。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** 対象タスクのID。 */
  @Column(name = "task_id", nullable = false)
  protected SnowflakeId taskId;

  /** 変更種別。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "change_type", nullable = false, length = CHANGE_TYPE_MAX_LENGTH)
  protected ScopeChangeType changeType;

  /** 変更の理由（任意）。 */
  @Column(length = REASON_MAX_LENGTH)
  protected @Nullable String reason;

  /** 記録した従業員のID。 */
  @Column(name = "changed_by", nullable = false)
  protected SnowflakeId changedBy;

  /** 記録日時。 */
  @Column(name = "changed_at", nullable = false)
  protected LocalDateTime changedAt;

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

  /**
   * Sprint 範囲の変更を記録する（UC-SP-024）。
   *
   * @param id 記録ID
   * @param sprintId 対象 Sprint の ID
   * @param taskId 対象タスクの ID
   * @param changeType 変更種別
   * @param reason 理由（任意）
   * @param changedBy 記録した従業員の ID
   * @param now 記録日時
   * @return 作成した記録
   */
  public static SprintScopeChange record(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId sprintId,
      @NonNull SnowflakeId taskId,
      @NonNull ScopeChangeType changeType,
      @Nullable String reason,
      @NonNull SnowflakeId changedBy,
      @NonNull LocalDateTime now) {
    return SprintScopeChange.builder()
        .id(id)
        .sprintId(sprintId)
        .taskId(taskId)
        .changeType(changeType)
        .reason(reason)
        .changedBy(changedBy)
        .changedAt(now)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }
}
