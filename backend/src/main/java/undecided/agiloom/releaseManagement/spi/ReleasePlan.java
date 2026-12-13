package undecided.agiloom.releaseManagement.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース計画（INF-AD-01、UC-AD-001）。
 *
 * <p>同じプロダクトで、リリース名と対象バージョンが同じ計画は 1 つだけ（INF-AD-01 の同一性・単一性）。対象プロダクトは他モジュール
 * （productDiscovery）の管理対象のため、ID で参照する。項目の最大文字数は定数を正とし、検証・列定義・テストはこの定数を参照する
 * （ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "releases",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_releases_product_name_version",
          columnNames = {"product_id", "name", "target_version"})
    })
@Getter
public class ReleasePlan {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ReleasePlan() {}

  /** リリース名の最大文字数（物理モデル releases.name、docs/plans/issue-774-plan.md D4）。 */
  public static final int NAME_MAX_LENGTH = 100;

  /** 対象バージョンの最大文字数（EVT-AD-001 の制約、D3）。 */
  public static final int TARGET_VERSION_MAX_LENGTH = 100;

  /** 依存関係の最大文字数（EVT-AD-001 の制約、D5）。 */
  public static final int DEPENDENCIES_MAX_LENGTH = 1000;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** リリース計画の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 対象プロダクトの ID。 */
  @Column(name = "product_id", nullable = false, updatable = false)
  protected SnowflakeId productId;

  /** リリース名（必須）。 */
  @Column(nullable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** 対象バージョン（必須）。 */
  @Column(name = "target_version", nullable = false, length = TARGET_VERSION_MAX_LENGTH)
  protected String targetVersion;

  /** 計画日付（必須）。 */
  @Column(name = "planned_date", nullable = false)
  protected LocalDate plannedDate;

  /** 依存関係（任意。未入力は null）。 */
  @Column(length = DEPENDENCIES_MAX_LENGTH)
  protected @Nullable String dependencies;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected ReleasePlanStatus status;

  /** 作成者（計画した従業員の ID）。 */
  @Column(name = "created_by", nullable = false, updatable = false)
  protected SnowflakeId createdBy;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private ReleasePlan(
      SnowflakeId id,
      SnowflakeId productId,
      String name,
      String targetVersion,
      LocalDate plannedDate,
      @Nullable String dependencies,
      SnowflakeId createdBy,
      LocalDateTime now) {
    this.id = id;
    this.productId = productId;
    this.name = name;
    this.targetVersion = targetVersion;
    this.plannedDate = plannedDate;
    this.dependencies = dependencies;
    this.status = ReleasePlanStatus.PLANNED;
    this.createdBy = createdBy;
    this.createdAt = now;
    this.updatedAt = now;
  }

  /**
   * リリースを計画する（UC-AD-001 基本フロー3〜5）。状態は計画中（PLANNED）になる。操作者の権限と重複の検証は呼び出し側で行う。
   *
   * @param id リリース計画の ID
   * @param productId 対象プロダクトの ID
   * @param name リリース名
   * @param targetVersion 対象バージョン
   * @param plannedDate 計画日付
   * @param dependencies 依存関係（任意）。空白だけの場合は未入力として null にする
   * @param createdBy 計画した従業員の ID
   * @param now 作成日時
   * @return 計画中のリリース計画
   * @throws NullPointerException ID・プロダクト ID・リリース名・対象バージョン・計画日付・作成者・作成日時のいずれかが null の場合
   * @throws IllegalArgumentException リリース名・対象バージョンが空白の場合、または最大文字数を超える項目がある場合
   */
  public static ReleasePlan plan(
      SnowflakeId id,
      SnowflakeId productId,
      String name,
      String targetVersion,
      LocalDate plannedDate,
      @Nullable String dependencies,
      SnowflakeId createdBy,
      LocalDateTime now) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(productId, "productId");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(targetVersion, "targetVersion");
    Objects.requireNonNull(plannedDate, "plannedDate");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(now, "now");
    requireReleaseTarget(name, targetVersion);
    return new ReleasePlan(
        id,
        productId,
        name,
        targetVersion,
        plannedDate,
        normalizeDependencies(dependencies),
        createdBy,
        now);
  }

  /**
   * リリース対象・計画日付・依存関係を更新する（UC-AD-002 基本フロー4〜6）。すべての項目を入力値で置き換え、依存関係の正規化と検証は計画時と
   * 同じ規則で行う。ID・プロダクト ID・状態・作成者・作成日時は変えない。操作者の権限と重複の検証は呼び出し側で行う。
   *
   * @param name リリース名
   * @param targetVersion 対象バージョン
   * @param plannedDate 計画日付
   * @param dependencies 依存関係（任意）。null または空白だけの場合は未入力として null にする
   * @param now 更新日時
   * @throws NullPointerException リリース名・対象バージョン・計画日付・更新日時のいずれかが null の場合
   * @throws IllegalArgumentException リリース名・対象バージョンが空白の場合、または最大文字数を超える項目がある場合
   */
  public void update(
      String name,
      String targetVersion,
      LocalDate plannedDate,
      @Nullable String dependencies,
      LocalDateTime now) {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(targetVersion, "targetVersion");
    Objects.requireNonNull(plannedDate, "plannedDate");
    Objects.requireNonNull(now, "now");
    requireReleaseTarget(name, targetVersion);
    String normalizedDependencies = normalizeDependencies(dependencies);
    this.name = name;
    this.targetVersion = targetVersion;
    this.plannedDate = plannedDate;
    this.dependencies = normalizedDependencies;
    this.updatedAt = now;
  }

  private static void requireReleaseTarget(String name, String targetVersion) {
    requireText(name, "Release name", NAME_MAX_LENGTH);
    requireText(targetVersion, "Target version", TARGET_VERSION_MAX_LENGTH);
  }

  /** 空白だけの依存関係は未入力として null にし、最大文字数を超える場合は拒否する。 */
  private static @Nullable String normalizeDependencies(@Nullable String dependencies) {
    String normalized = dependencies == null || dependencies.isBlank() ? null : dependencies;
    if (normalized != null && normalized.length() > DEPENDENCIES_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Dependencies must be at most " + DEPENDENCIES_MAX_LENGTH + " characters");
    }
    return normalized;
  }

  private static void requireText(String value, String label, int maxLength) {
    if (value.isBlank()) {
      throw new IllegalArgumentException(label + " is required");
    }
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          label + " must be at most " + maxLength + " characters");
    }
  }
}
