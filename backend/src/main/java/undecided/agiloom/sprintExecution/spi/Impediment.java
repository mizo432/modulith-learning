package undecided.agiloom.sprintExecution.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import static com.github.mizo432.shared.common.precondition.ObjectPrecondition.checkNotNull;

import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 障害事項エンティティ。
 *
 * <p>Sprint 内の障害事項を管理します。開発の進捗を妨げる要因を記録し、チームが協力して解決するために使用されます。
 * 障害事項は状態遷移（NEW → IN_PROGRESS → RESOLVED）を持ち、適切なフローで管理されます。
 *
 * <p>C7修正により{@code @Data}は{@code @Getter}に置き換えられ、{@code create()}ファクトリメソッドを使用して
 * インスタンスを作成します。{@code @Builder}は既存のコードとの互換性のために維持されています。
 */
@Entity
@Table(schema = "undecided_ag", name = "impediments")
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Impediment {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Impediment() {}

  /** タイトル（title）の最大文字数。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 阻害要因（description）の最大文字数（UC-SP-009 制約2「阻害要因は1000文字以内」）。 */
  public static final int DESCRIPTION_MAX_LENGTH = 1000;

  /** 影響（impact）の最大文字数。 */
  public static final int IMPACT_MAX_LENGTH = 1000;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** 障害事項の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id
  protected SnowflakeId id;

  /** 関連するSprintのID。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** 障害事項のタイトル。簡潔に問題を表現します。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 障害事項の詳細な説明（阻害要因）。問題の内容や背景を記述します。 */
  @Column(nullable = false, length = DESCRIPTION_MAX_LENGTH)
  protected String description;

  /** 障害事項が与える影響。開発進捗やビジネスへの影響を記述します。 */
  @Column(length = IMPACT_MAX_LENGTH)
  protected @Nullable String impact;

  /** 障害事項の担当者のID。nullの場合は未割り当てです。 */
  @Column(name = "assignee_id")
  protected @Nullable SnowflakeId assigneeId;

  /** 障害事項の状態（NEW, IN_PROGRESS, RESOLVEDなど）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  @Builder.Default
  protected ImpedimentStatus status = ImpedimentStatus.NEW;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 障害事項が解決された日時。nullの場合は未解決です。 */
  @Column(name = "resolved_at")
  protected @Nullable LocalDateTime resolvedAt;

  /** 障害事項が作成された日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 障害事項が最後に更新された日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 障害事項が論理削除された日時。nullの場合は未削除です。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

    /**
     * 障害事項を新規作成します。
     *
     * @param id ID
     * @param sprintId Sprint ID
     * @param title タイトル
     * @param description 説明
     * @param impact 影響
     * @param assigneeId 担当者ID
     * @param status 状態
     * @param resolvedAt 解決日時
     * @param createdAt 作成日時
     * @param updatedAt 更新日時
     * @param deletedAt 削除日時
     * @return 新規作成されたImpedimentインスタンス
     */
    public static Impediment create(
            @NonNull SnowflakeId id,
            @NonNull SnowflakeId sprintId,
            @NonNull String title,
            @NonNull String description,
            @Nullable String impact,
            @Nullable SnowflakeId assigneeId,
            @NonNull ImpedimentStatus status,
            @Nullable LocalDateTime resolvedAt,
            @NonNull LocalDateTime createdAt,
            @NonNull LocalDateTime updatedAt,
            @Nullable LocalDateTime deletedAt) {
        return Impediment.builder()
                .id(id)
                .sprintId(sprintId)
                .title(title)
                .description(description)
                .impact(impact)
                .assigneeId(assigneeId)
                .status(status)
                .resolvedAt(resolvedAt)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .deletedAt(deletedAt)
                .build();
    }

    public void resolve(@NonNull LocalDateTime now) {
        if (this.status != ImpedimentStatus.IN_PROGRESS) {
            throw new IllegalStateException("Impediment can only be resolved from IN_PROGRESS status, current status: " + this.status);
        }
        this.status = ImpedimentStatus.RESOLVED;
        this.resolvedAt = now;
        this.updatedAt = now;
    }

    public void startWorkingOn(@NonNull LocalDateTime now) {
        if (this.status != ImpedimentStatus.NEW) {
            throw new IllegalStateException("Impediment can only start working on from NEW status, current status: " + this.status);
        }
        this.status = ImpedimentStatus.IN_PROGRESS;
        this.updatedAt = now;
    }

    /**
     * 解消状況（状態）と担当を更新します（UC-SP-010）。
     *
     * <p>状態を変えない（担当のみ変更）、NEW → IN_PROGRESS、IN_PROGRESS → RESOLVED の遷移のみ許可します。
     * 解消済み（RESOLVED）の障害は更新できません。担当に null を指定すると未割り当てにします。
     *
     * @param status 更新後の状態
     * @param assigneeId 更新後の担当者ID（未割り当ての場合は null）
     * @param now 更新日時
     * @throws IllegalStateException 許可されない状態遷移、または解消済みの障害を更新しようとした場合
     */
    public void changeResolution(
            @NonNull ImpedimentStatus status, @Nullable SnowflakeId assigneeId, @NonNull LocalDateTime now) {
        checkNotNull(status, () -> new IllegalArgumentException("status must not be null"));
        if (this.status == ImpedimentStatus.RESOLVED) {
            throw new IllegalStateException("Resolved impediment cannot be updated: " + this.id.value());
        }
        if (status != this.status) {
            if (status == ImpedimentStatus.IN_PROGRESS) {
                startWorkingOn(now);
            } else if (status == ImpedimentStatus.RESOLVED) {
                resolve(now);
            } else {
                throw new IllegalStateException(
                        "Impediment cannot change status from " + this.status + " to " + status);
            }
        }
        this.assigneeId = assigneeId;
        this.updatedAt = now;
    }

    public void update(@NonNull String title, @NonNull String description, @Nullable String impact, @Nullable SnowflakeId assigneeId, @NonNull LocalDateTime now) {
        checkNotNull(title, () -> new IllegalArgumentException("title must not be null"));
        checkNotNull(description, () -> new IllegalArgumentException("description must not be null"));
        this.title = title;
        this.description = description;
        this.impact = impact;
        this.assigneeId = assigneeId;
        this.updatedAt = now;
    }
}
