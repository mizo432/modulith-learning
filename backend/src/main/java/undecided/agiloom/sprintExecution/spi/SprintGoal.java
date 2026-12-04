package undecided.agiloom.sprintExecution.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint目標エンティティ。
 *
 * <p>Sprint の目標を管理します。チームがSprintの期間中に達成すべき目標を明確にし、
 * Sprintの方向性を示すために使用されます。
 *
 * <p>C7修正により{@code @Data}は{@code @Getter}に置き換えられ、{@code create()}ファクトリメソッドを使用して
 * インスタンスを作成します。{@code @Builder}は既存のコードとの互換性のために維持されています。
 */
@Entity
@Table(name = "sprint_goals", uniqueConstraints = {
    @UniqueConstraint(name = "uk_sprint_goal_sprint", columnNames = {"sprintId"})
})
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SprintGoal {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SprintGoal() {}

  /** Sprint目標の一意な識別子。 */
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  protected SnowflakeId id;

  /** 関連するSprintのID。一意制約が設定されており、Sprintごとに1つの目標のみを設定できます。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** Sprint目標の詳細な説明。チームが達成すべき具体的な目標を記述します。 */
  @Column(name = "goal_description", nullable = false, length = 1000)
  protected String goalDescription;

  /** 目標に関連する項目の一覧。バックログ項目やタスクのIDなどを記録します。 */
  @Column(name = "related_items", length = 2000)
  protected @Nullable String relatedItems;

  /** Sprint目標が作成された日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** Sprint目標が最後に更新された日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** Sprint目標が論理削除された日時。nullの場合は未削除です。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

    /**
     * Sprint目標を新規作成します。
     *
     * @param id ID
     * @param sprintId Sprint ID
     * @param goalDescription 目標説明
     * @param relatedItems 関連項目
     * @param createdAt 作成日時
     * @param updatedAt 更新日時
     * @param deletedAt 削除日時
     * @return 新規作成されたSprintGoalインスタンス
     */
    public static SprintGoal create(
            @NonNull SnowflakeId id,
            @NonNull SnowflakeId sprintId,
            @NonNull String goalDescription,
            @Nullable String relatedItems,
            @NonNull LocalDateTime createdAt,
            @NonNull LocalDateTime updatedAt,
            @Nullable LocalDateTime deletedAt) {
        return SprintGoal.builder()
                .id(id)
                .sprintId(sprintId)
                .goalDescription(goalDescription)
                .relatedItems(relatedItems)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .deletedAt(deletedAt)
                .build();
    }

    public void update(@NonNull String goalDescription, String relatedItems, @NonNull LocalDateTime now) {
        this.goalDescription = goalDescription;
        this.relatedItems = relatedItems;
        this.updatedAt = now;
    }
}
