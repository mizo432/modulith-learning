package undecided.agiloom.priorityDecision.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 要求項目のコスト見積り（INF-PR-05、UC-PR-007 コストを見積もる）。
 *
 * <p>要求項目はバックログアイテム（requirementBacklog の管理対象）で、ID で参照する。1 つの要求項目にコスト見積りは 1 つだけで
 * （INF-PR-05 単一性）、見積もり直すと同じ見積りを更新する（INF-PR-05 状態遷移「見積もり済み → 見積もり済み」、BUC-PR-02
 * アクティビティ6、docs/plans/issue-1022-plan.md M6・M10）。状態の列は持たず、見積りがないことで未見積もりを表す（M6）。見積もった
 * 担当者と日時を記録する（BUC-PR-02 制約2）。備考は UC-PR-007 の入力にないため持たない（M7）。優先順位スコア（{@link PriorityScore}）
 * とは別に持つ（M9）。
 *
 * <p>実装コストは必須（UC-PR-007 代替フロー3a）、維持コストは任意で、値があるときだけ検証する（M3）。どちらも {@link #COST_MIN} 以上
 * {@link #COST_MAX} 以下の整数で（INF-PR-05 Integer、M4）、単位（{@link CostUnit}）は両方に共通で必須（UC-PR-007 制約1、M5）。日時は
 * 集約にセットする時点でマイクロ秒に切り捨てる。PostgreSQL の timestamp はマイクロ秒までしか保持しないため、DB の往復で応答・イベントの
 * 日時が保存した値と食い違うのを防ぐ（#1287）。範囲・桁数・最大文字数は以下の定数を正とし、検証・列定義・API の検証・テストはこの定数を
 * 参照する（ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "cost_estimates",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_cost_estimates_backlog_item",
          columnNames = {"backlog_item_id"})
    })
@Getter
public class CostEstimate {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected CostEstimate() {}

  /** 実装コスト・維持コストの下限（EVT-PR-006・SCR-010「1以上」、docs/plans/issue-1022-plan.md M4）。 */
  public static final int COST_MIN = 1;

  /** 実装コスト・維持コストの上限（INF-PR-05 Integer の上限。業務上の上限はソースにないため作らない、M4）。 */
  public static final int COST_MAX = Integer.MAX_VALUE;

  /** 実装コスト・維持コストの整数部の最大桁数（{@link #COST_MAX} の桁数）。 */
  public static final int COST_INTEGER_DIGITS = 10;

  /** コストの単位（cost_unit）コード値の最大文字数（VARCHAR(20)、M5）。 */
  public static final int COST_UNIT_MAX_LENGTH = 20;

  /** コスト見積りの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 見積もった要求項目（バックログアイテム）の ID。一意制約により要求項目ごとに 1 つだけ持つ。 */
  @Column(name = "backlog_item_id", nullable = false, updatable = false)
  protected SnowflakeId backlogItemId;

  /** 実装コスト（必須）。 */
  @Column(name = "implementation_cost", nullable = false)
  protected int implementationCost;

  /** 維持コスト（任意）。 */
  @Column(name = "maintenance_cost")
  protected @Nullable Integer maintenanceCost;

  /** コストの単位（実装コストと維持コストに共通）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "cost_unit", nullable = false, length = COST_UNIT_MAX_LENGTH)
  protected CostUnit costUnit;

  /** 見積もり者（最後に見積もった従業員の ID）。 */
  @Column(name = "estimated_by", nullable = false)
  protected SnowflakeId estimatedBy;

  /** 見積もり日時（最後に見積もった日時、マイクロ秒精度）。 */
  @Column(name = "estimated_at", nullable = false)
  protected LocalDateTime estimatedAt;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 作成日時（初めて見積もった日時）。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private CostEstimate(
      SnowflakeId id,
      SnowflakeId backlogItemId,
      int implementationCost,
      @Nullable Integer maintenanceCost,
      CostUnit costUnit,
      SnowflakeId estimatedBy,
      LocalDateTime estimatedAt) {
    this.id = id;
    this.backlogItemId = backlogItemId;
    this.implementationCost = implementationCost;
    this.maintenanceCost = maintenanceCost;
    this.costUnit = costUnit;
    this.estimatedBy = estimatedBy;
    this.estimatedAt = estimatedAt;
    this.createdAt = estimatedAt;
    this.updatedAt = estimatedAt;
  }

  /**
   * コスト見積りのない要求項目を初めて見積もる（UC-PR-007 基本フロー3〜5）。見積もり日時はマイクロ秒に切り捨て、作成日時・更新日時も
   * 同じ値にする。操作者の権限と要求項目の存在の検証は呼び出し側で行う。
   *
   * @param id コスト見積りの ID
   * @param backlogItemId 見積もる要求項目（バックログアイテム）の ID
   * @param implementationCost 実装コスト（{@link #COST_MIN} 以上）
   * @param maintenanceCost 維持コスト（任意。{@link #COST_MIN} 以上）
   * @param costUnit コストの単位
   * @param estimatedBy 見積もった従業員の ID
   * @param estimatedAt 見積もり日時
   * @return 見積もり済みのコスト見積り
   * @throws NullPointerException 維持コスト以外の参照型の引数のいずれかが null の場合
   * @throws IllegalArgumentException 実装コスト・維持コストが下限より小さい場合
   */
  public static CostEstimate estimate(
      SnowflakeId id,
      SnowflakeId backlogItemId,
      int implementationCost,
      @Nullable Integer maintenanceCost,
      CostUnit costUnit,
      SnowflakeId estimatedBy,
      LocalDateTime estimatedAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(backlogItemId, "backlogItemId");
    Objects.requireNonNull(costUnit, "costUnit");
    Objects.requireNonNull(estimatedBy, "estimatedBy");
    Objects.requireNonNull(estimatedAt, "estimatedAt");
    return new CostEstimate(
        id,
        backlogItemId,
        implementationCostOf(implementationCost),
        maintenanceCostOf(maintenanceCost),
        costUnit,
        estimatedBy,
        truncateToMicros(estimatedAt));
  }

  /**
   * 見積もり直す（INF-PR-05 見積もり済み → 見積もり済み、BUC-PR-02 アクティビティ6「評価結果の更新」）。実装コスト・維持コスト・単位・
   * 見積もり者・見積もり日時・更新日時を書き換え、ID・要求項目・作成日時は変えない。本文全体の置き換えとして扱い、省略した維持コストは
   * null にする（docs/plans/issue-1022-plan.md の設計判断）。前回と同じ値でも見積もり者と見積もり日時を記録し直す。見積もり日時は
   * マイクロ秒に切り捨てる。入力をすべて検証してから書き換える。
   *
   * @param newImplementationCost 実装コスト
   * @param newMaintenanceCost 維持コスト（任意）
   * @param newCostUnit コストの単位
   * @param newEstimatedBy 見積もった従業員の ID
   * @param newEstimatedAt 見積もり日時
   * @throws NullPointerException 単位・見積もり者・見積もり日時が null の場合
   * @throws IllegalArgumentException 実装コスト・維持コストが下限より小さい場合
   */
  public void reestimate(
      int newImplementationCost,
      @Nullable Integer newMaintenanceCost,
      CostUnit newCostUnit,
      SnowflakeId newEstimatedBy,
      LocalDateTime newEstimatedAt) {
    Objects.requireNonNull(newCostUnit, "costUnit");
    Objects.requireNonNull(newEstimatedBy, "estimatedBy");
    Objects.requireNonNull(newEstimatedAt, "estimatedAt");
    int implementation = implementationCostOf(newImplementationCost);
    Integer maintenance = maintenanceCostOf(newMaintenanceCost);
    LocalDateTime truncated = truncateToMicros(newEstimatedAt);
    this.implementationCost = implementation;
    this.maintenanceCost = maintenance;
    this.costUnit = newCostUnit;
    this.estimatedBy = newEstimatedBy;
    this.estimatedAt = truncated;
    this.updatedAt = truncated;
  }

  /** 実装コストが下限以上であることを確かめる。上限は int の範囲で保たれる。 */
  private static int implementationCostOf(int implementationCost) {
    return requireAtLeastMin(implementationCost, "Implementation cost");
  }

  /** 維持コストが下限以上であることを確かめる。省略（null）はそのまま返す。 */
  private static @Nullable Integer maintenanceCostOf(@Nullable Integer maintenanceCost) {
    return maintenanceCost == null ? null : requireAtLeastMin(maintenanceCost, "Maintenance cost");
  }

  /**
   * コストが {@link #COST_MIN} 以上であることを確かめる。
   *
   * @throws IllegalArgumentException 下限より小さい場合
   */
  private static int requireAtLeastMin(int cost, String name) {
    if (cost < COST_MIN) {
      throw new IllegalArgumentException(name + " must be at least " + COST_MIN);
    }
    return cost;
  }

  /** PostgreSQL の timestamp が保持できるマイクロ秒精度に切り捨てる。 */
  private static LocalDateTime truncateToMicros(LocalDateTime dateTime) {
    return dateTime.truncatedTo(ChronoUnit.MICROS);
  }
}
