package undecided.agiloom.sprintExecution.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * アクティビティエンティティ。
 *
 * <p>Sprint 内のアクティビティを記録します。チームメンバーの行動や出来事を追跡し、
 * Sprintの進捗状況を可視化するために使用されます。
 *
 * <p>C7修正により{@code @Data}は{@code @Getter}に置き換えられ、{@code create()}ファクトリメソッドを使用して
 * インスタンスを作成します。{@code @Builder}は既存のコードとの互換性のために維持されています。
 */
@Entity
@Table(schema = "undecided_ag", name = "activities")
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Activity {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Activity() {}

  /** 説明（description）の最大文字数。 */
  public static final int DESCRIPTION_MAX_LENGTH = 2000;

  /** アクティビティ種別（activityType）コード値の最大文字数。 */
  public static final int ACTIVITY_TYPE_MAX_LENGTH = 30;

  /** アクティビティの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id
  protected SnowflakeId id;

  /** 関連するSprintのID。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** アクティビティを実行したユーザーのID。 */
  @Column(name = "actor_id", nullable = false)
  protected SnowflakeId actorId;

  /** アクティビティの種類（TASK_CREATED, TASK_UPDATED, COMMENT_ADDEDなど）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "activity_type", nullable = false, length = ACTIVITY_TYPE_MAX_LENGTH)
  protected ActivityType activityType;

  /** アクティビティの詳細な説明。 */
  @Column(length = DESCRIPTION_MAX_LENGTH)
  protected @Nullable String description;

  /** 対象となるSprint Backlog項目のID（EVT-SP-016 の target_item_id）。nullの場合は対象項目なし。 */
  @Column(name = "target_item_id")
  protected @Nullable SnowflakeId targetItemId;

  /** アクティビティが作成された日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

    /**
     * アクティビティを新規作成します。
     *
     * @param id ID
     * @param sprintId Sprint ID
     * @param actorId アクター ID
     * @param activityType アクティビティ種別
     * @param description 説明
     * @param targetItemId 対象Sprint Backlog項目ID
     * @param createdAt 作成日時
     * @return 新規作成されたActivityインスタンス
     */
    public static Activity create(
            @NonNull SnowflakeId id,
            @NonNull SnowflakeId sprintId,
            @NonNull SnowflakeId actorId,
            @NonNull ActivityType activityType,
            @Nullable String description,
            @Nullable SnowflakeId targetItemId,
            @NonNull LocalDateTime createdAt) {
        return Activity.builder()
                .id(id)
                .sprintId(sprintId)
                .actorId(actorId)
                .activityType(activityType)
                .description(description)
                .targetItemId(targetItemId)
                .createdAt(createdAt)
                .build();
    }
}
