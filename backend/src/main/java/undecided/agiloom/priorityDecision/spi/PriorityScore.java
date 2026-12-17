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
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 要求項目の優先順位スコア（INF-PR-02、UC-PR-004 価値を評価する）。
 *
 * <p>要求項目はバックログアイテム（requirementBacklog の管理対象）で、ID で参照する。1 つの要求項目に優先順位スコアは 1 つだけで
 * （INF-PR-02 単一性）、評価し直すと同じスコアを更新する（BUC-PR-02 アクティビティ6）。評価した担当者と日時を記録する（BUC-PR-02
 * 制約2）。
 *
 * <p>今回持つのは価値スコアと評価の記録だけで、優先順位・計算日時は UC-PR-008 で加える（docs/plans/issue-1019-plan.md M3）。
 * コストはこのスコアに持たず、コスト見積り（INF-PR-05）として別に持つ（docs/plans/issue-1022-plan.md M9）。Kano カテゴリはこのスコアに持たず、Kano 分類結果（INF-PR-03、
 * {@code KanoClassificationResult}）として別に持つ（docs/plans/issue-1020-plan.md M3）。リスクもこのスコアに持たず、リスク評価結果
 * （INF-PR-04）として別に持つ（docs/plans/issue-1021-plan.md M10）。状態は評価中だけを持ち、未評価は
 * スコアがないことで表す（M5）。価値スコアの範囲と状態の最大文字数は以下の定数を正とし、検証・列定義・API の検証・テストはこの定数を参照する（ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "priority_scores",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_priority_scores_backlog_item",
          columnNames = {"backlog_item_id"})
    })
@Getter
public class PriorityScore {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected PriorityScore() {}

  /** 価値スコアの下限（UC-PR-004 制約1）。 */
  public static final int VALUE_SCORE_MIN = 1;

  /** 価値スコアの上限（UC-PR-004 制約1）。 */
  public static final int VALUE_SCORE_MAX = 10;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** 優先順位スコアの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 評価した要求項目（バックログアイテム）の ID。一意制約により要求項目ごとに 1 つだけ持つ。 */
  @Column(name = "backlog_item_id", nullable = false, updatable = false)
  protected SnowflakeId backlogItemId;

  /** 価値スコア（{@link #VALUE_SCORE_MIN}〜{@link #VALUE_SCORE_MAX} の整数）。 */
  @Column(name = "value_score", nullable = false)
  protected int valueScore;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected PriorityScoreStatus status;

  /** 評価者（最後に評価した従業員の ID）。 */
  @Column(name = "evaluated_by", nullable = false)
  protected SnowflakeId evaluatedBy;

  /** 評価日時（最後に評価した日時）。 */
  @Column(name = "evaluated_at", nullable = false)
  protected LocalDateTime evaluatedAt;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 作成日時（初めて評価した日時）。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private PriorityScore(
      SnowflakeId id,
      SnowflakeId backlogItemId,
      int valueScore,
      SnowflakeId evaluatedBy,
      LocalDateTime evaluatedAt) {
    this.id = id;
    this.backlogItemId = backlogItemId;
    this.valueScore = valueScore;
    this.status = PriorityScoreStatus.EVALUATING;
    this.evaluatedBy = evaluatedBy;
    this.evaluatedAt = evaluatedAt;
    this.createdAt = evaluatedAt;
    this.updatedAt = evaluatedAt;
  }

  /**
   * スコアのない要求項目を初めて評価する（UC-PR-004 基本フロー3〜5、INF-PR-02 未評価 → 評価中）。作成日時・更新日時は評価日時に
   * なる。操作者の権限と要求項目の存在の検証は呼び出し側で行う。
   *
   * @param id 優先順位スコアの ID
   * @param backlogItemId 評価する要求項目（バックログアイテム）の ID
   * @param valueScore 価値スコア
   * @param evaluatedBy 評価した従業員の ID
   * @param evaluatedAt 評価日時
   * @return 評価中の優先順位スコア
   * @throws NullPointerException 価値スコア以外の引数のいずれかが null の場合
   * @throws IllegalArgumentException 価値スコアが範囲外の場合（代替フロー3a）
   */
  public static PriorityScore evaluate(
      SnowflakeId id,
      SnowflakeId backlogItemId,
      int valueScore,
      SnowflakeId evaluatedBy,
      LocalDateTime evaluatedAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(backlogItemId, "backlogItemId");
    Objects.requireNonNull(evaluatedBy, "evaluatedBy");
    Objects.requireNonNull(evaluatedAt, "evaluatedAt");
    validateValueScore(valueScore);
    return new PriorityScore(id, backlogItemId, valueScore, evaluatedBy, evaluatedAt);
  }

  /**
   * 評価し直す（BUC-PR-02 アクティビティ6「評価結果の更新」）。価値スコア・評価者・評価日時・更新日時を書き換え、ID・要求項目・状態・
   * 作成日時は変えない。前回と同じ価値スコアでも評価者と評価日時を記録し直す（docs/plans/issue-1019-plan.md D9）。範囲外のときは
   * 何も書き換えない。
   *
   * @param newValueScore 価値スコア
   * @param newEvaluatedBy 評価した従業員の ID
   * @param newEvaluatedAt 評価日時
   * @throws NullPointerException 評価者・評価日時が null の場合
   * @throws IllegalArgumentException 価値スコアが範囲外の場合（代替フロー3a）
   */
  public void reevaluate(int newValueScore, SnowflakeId newEvaluatedBy, LocalDateTime newEvaluatedAt) {
    Objects.requireNonNull(newEvaluatedBy, "evaluatedBy");
    Objects.requireNonNull(newEvaluatedAt, "evaluatedAt");
    validateValueScore(newValueScore);
    this.valueScore = newValueScore;
    this.evaluatedBy = newEvaluatedBy;
    this.evaluatedAt = newEvaluatedAt;
    this.updatedAt = newEvaluatedAt;
  }

  /**
   * 価値スコアが {@link #VALUE_SCORE_MIN}〜{@link #VALUE_SCORE_MAX} であることを検証する（UC-PR-004 制約1）。
   *
   * @throws IllegalArgumentException 範囲外の場合
   */
  private static void validateValueScore(int valueScore) {
    if (valueScore < VALUE_SCORE_MIN || valueScore > VALUE_SCORE_MAX) {
      throw new IllegalArgumentException(
          "Value score must be between "
              + VALUE_SCORE_MIN
              + " and "
              + VALUE_SCORE_MAX
              + " but was "
              + valueScore);
    }
  }
}
