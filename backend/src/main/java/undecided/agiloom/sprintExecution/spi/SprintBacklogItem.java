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
 * Sprintバックログ項目エンティティ。
 *
 * <p>Sprint に含まれるバックログ項目を管理します。タスクやストーリーの状態、担当者、進捗状況を追跡し、
 * Sprintの進捗を可視化するために使用されます。
 *
 * <p>C7修正により{@code @Data}は{@code @Getter}に置き換えられ、{@code create()}ファクトリメソッドを使用して
 * インスタンスを作成します。{@code @Builder}は既存のコードとの互換性のために維持されています。
 */
@Entity
@Table(schema = "undecided_ag", name = "sprint_backlog_items")
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SprintBacklogItem {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SprintBacklogItem() {}

  /** 作業内容（workDescription）の最大文字数。 */
  public static final int WORK_DESCRIPTION_MAX_LENGTH = 2000;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** Sprint Backlog項目の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id
  protected SnowflakeId id;

  /** 関連するSprintのID。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** バックログ項目のID。 */
  @Column(name = "backlog_item_id", nullable = false)
  protected SnowflakeId backlogItemId;

  /** 作業の詳細な説明。 */
  @Column(name = "work_description", length = WORK_DESCRIPTION_MAX_LENGTH)
  protected @Nullable String workDescription;

  /** タスクの状態（TODO, IN_PROGRESS, DONEなど）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  @Builder.Default
  protected TaskStatus status = TaskStatus.TODO;

  /** 担当者のID。nullの場合は未割り当てです。 */
  @Column(name = "assignee_id")
  protected @Nullable SnowflakeId assigneeId;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** バックログ項目が作成された日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** バックログ項目が最後に更新された日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** バックログ項目が論理削除された日時。nullの場合は未削除です。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

    /**
     * Sprintバックログ項目を新規作成します。
     *
     * @param id ID
     * @param sprintId Sprint ID
     * @param backlogItemId バックログ項目ID
     * @param workDescription 作業説明
     * @param status 状態
     * @param assigneeId 担当者ID
     * @param createdAt 作成日時
     * @param updatedAt 更新日時
     * @param deletedAt 削除日時
     * @return 新規作成されたSprintBacklogItemインスタンス
     */
    public static SprintBacklogItem create(
            @NonNull SnowflakeId id,
            @NonNull SnowflakeId sprintId,
            @NonNull SnowflakeId backlogItemId,
            @Nullable String workDescription,
            @NonNull TaskStatus status,
            @Nullable SnowflakeId assigneeId,
            @NonNull LocalDateTime createdAt,
            @NonNull LocalDateTime updatedAt,
            @Nullable LocalDateTime deletedAt) {
        return SprintBacklogItem.builder()
                .id(id)
                .sprintId(sprintId)
                .backlogItemId(backlogItemId)
                .workDescription(workDescription)
                .status(status)
                .assigneeId(assigneeId)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .deletedAt(deletedAt)
                .build();
    }

    public void updateStatus(@NonNull TaskStatus status, @NonNull LocalDateTime now) {
        this.status = status;
        this.updatedAt = now;
    }

    /**
     * カンバンボード上で状態を移動します（UC-SP-008）。
     *
     * <p>{@link TaskStatus#canTransitionTo} で定義された遷移のみ許可します（COND-SP-04）。
     * 作業中へ移動する場合は担当者が設定されている必要があります（COND-SP-02）。
     *
     * @param target 移動先の状態
     * @param now 更新日時
     * @throws IllegalStateException 定義されていない遷移、または担当者未設定で作業中へ移動しようとした場合
     */
    public void moveTo(@NonNull TaskStatus target, @NonNull LocalDateTime now) {
        if (!status.canTransitionTo(target)) {
            throw new IllegalStateException(
                    "Invalid status transition: " + status + " -> " + target);
        }
        if (target == TaskStatus.IN_PROGRESS && assigneeId == null) {
            throw new IllegalStateException(
                    "Sprint Backlog item must have an assignee to move to " + target);
        }
        this.status = target;
        this.updatedAt = now;
    }

    /**
     * インクリメントを完成確認し、完了へ移動します（UC-SP-015）。
     *
     * <p>完成の定義（DoD）との照合結果を先に判定し（基本フロー4、COND-SP-05）、満たす場合だけ
     * {@link #moveTo} で完了へ遷移します。遷移ルール（COND-SP-04）は {@link #moveTo} が検証します。
     *
     * @param definitionOfDoneSatisfied 完成の定義を満たすと確認者が判定したか
     * @param now 更新日時
     * @throws IllegalStateException 完成の定義を満たさない場合（代替フロー4a）、または完了へ遷移できない状態の場合
     */
    public void confirmIncrement(boolean definitionOfDoneSatisfied, @NonNull LocalDateTime now) {
        if (!definitionOfDoneSatisfied) {
            throw new IllegalStateException(
                    "Sprint Backlog item does not satisfy the Definition of Done");
        }
        moveTo(TaskStatus.DONE, now);
    }

    public void assignTo(SnowflakeId assigneeId, @NonNull LocalDateTime now) {
        this.assigneeId = assigneeId;
        this.updatedAt = now;
    }

    public void update(@NonNull String workDescription, TaskStatus status, SnowflakeId assigneeId, @NonNull LocalDateTime now) {
        this.workDescription = workDescription;
        this.status = status;
        this.assigneeId = assigneeId;
        this.updatedAt = now;
    }
}
