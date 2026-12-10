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
 * 依存関係エンティティ。
 *
 * <p>Sprint 内のバックログ項目間の依存関係を管理します。タスクやストーリー間の依存関係を明確にし、
 * 開発の順序やブロック要因を把握するために使用されます。
 *
 * <p>C7修正により{@code @Data}は{@code @Getter}に置き換えられ、{@code create()}ファクトリメソッドを使用して
 * インスタンスを作成します。{@code @Builder}は既存のコードとの互換性のために維持されています。
 */
@Entity
@Table(schema = "undecided_ag", name = "sprint_dependencies")
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Dependency {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Dependency() {}

  /** 依存関係の説明（description）の最大文字数。 */
  public static final int DESCRIPTION_MAX_LENGTH = 1000;

  /** 依存関係の種類（dependencyType）コード値の最大文字数。 */
  public static final int DEPENDENCY_TYPE_MAX_LENGTH = 20;

  /** 依存関係の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id
  protected SnowflakeId id;

  /** 依存元のバックログ項目のID。 */
  @Column(name = "source_item_id", nullable = false)
  protected SnowflakeId sourceItemId;

  /** 依存先のバックログ項目のID。 */
  @Column(name = "target_item_id", nullable = false)
  protected SnowflakeId targetItemId;

  /** 依存関係の種類（BLOCKS, REQUIRES, AFFECTSなど）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "dependency_type", nullable = false, length = DEPENDENCY_TYPE_MAX_LENGTH)
  protected DependencyType dependencyType;

  /** 依存関係の詳細な説明。 */
  @Column(length = DESCRIPTION_MAX_LENGTH)
  protected @Nullable String description;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 依存関係が作成された日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 依存関係が最後に更新された日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 依存関係が論理削除された日時。nullの場合は未削除です。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

    /**
     * 依存関係を新規作成します。
     *
     * @param id ID
     * @param sourceItemId ソース項目ID
     * @param targetItemId ターゲット項目ID
     * @param dependencyType 依存種別
     * @param description 説明
     * @param createdAt 作成日時
     * @param updatedAt 更新日時
     * @param deletedAt 削除日時
     * @return 新規作成されたDependencyインスタンス
     */
    public static Dependency create(
            @NonNull SnowflakeId id,
            @NonNull SnowflakeId sourceItemId,
            @NonNull SnowflakeId targetItemId,
            @NonNull DependencyType dependencyType,
            @Nullable String description,
            @NonNull LocalDateTime createdAt,
            @NonNull LocalDateTime updatedAt,
            @Nullable LocalDateTime deletedAt) {
        return Dependency.builder()
                .id(id)
                .sourceItemId(sourceItemId)
                .targetItemId(targetItemId)
                .dependencyType(dependencyType)
                .description(description)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .deletedAt(deletedAt)
                .build();
    }

    public void update(@NonNull DependencyType dependencyType, String description, @NonNull LocalDateTime now) {
        this.dependencyType = dependencyType;
        this.description = description;
        this.updatedAt = now;
    }
}
