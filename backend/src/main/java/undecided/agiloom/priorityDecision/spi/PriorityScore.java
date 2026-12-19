package undecided.agiloom.priorityDecision.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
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
 * <p>価値スコアと評価の記録に加え、UC-PR-008 で計算した優先順位スコア（計算スコア）・優先順位・計算者・計算日時を持つ。計算前の行は
 * 4 つとも null で、計算すると 4 つとも値を持つ（docs/plans/issue-1023-plan.md D7・M7）。
 * コストはこのスコアに持たず、コスト見積り（INF-PR-05）として別に持つ（docs/plans/issue-1022-plan.md M9）。Kano カテゴリはこのスコアに持たず、Kano 分類結果（INF-PR-03、
 * {@code KanoClassificationResult}）として別に持つ（docs/plans/issue-1020-plan.md M3）。リスクもこのスコアに持たず、リスク評価結果
 * （INF-PR-04）として別に持つ（docs/plans/issue-1021-plan.md M10）。状態は評価中と未決定を持ち、未評価は
 * スコアがないことで表す（M5、docs/plans/issue-1023-plan.md M5）。価値スコア・計算スコア・優先順位の範囲と状態の最大文字数は以下の
 * 定数を正とし、検証・列定義・API の検証・テストはこの定数を参照する（ADR-002）。日時はマイクロ秒に切り捨てて保持する（#1287）。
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

  /** 計算スコアの下限（BR-PR-02）。 */
  public static final String CALCULATED_SCORE_MIN = "0.00";

  /** 計算スコアの上限（BR-PR-02）。 */
  public static final String CALCULATED_SCORE_MAX = "100.00";

  /** 計算スコアの整数部の桁数（上限 100 が収まる桁数）。 */
  public static final int CALCULATED_SCORE_INTEGER_DIGITS = 3;

  /** 計算スコアの小数部の桁数。 */
  public static final int CALCULATED_SCORE_FRACTION_DIGITS = 2;

  /** 優先順位の下限（1 位から付ける、docs/plans/issue-1023-plan.md D6）。 */
  public static final int PRIORITY_MIN = 1;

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

  /** 計算スコア（{@link #CALCULATED_SCORE_MIN}〜{@link #CALCULATED_SCORE_MAX}、BR-PR-02）。計算前は null。 */
  @Column(
      name = "calculated_score",
      precision = CALCULATED_SCORE_INTEGER_DIGITS + CALCULATED_SCORE_FRACTION_DIGITS,
      scale = CALCULATED_SCORE_FRACTION_DIGITS)
  protected @Nullable BigDecimal calculatedScore;

  /** 優先順位（{@link #PRIORITY_MIN} から、INF-PR-02 #7）。計算前は null。 */
  @Column(name = "priority")
  protected @Nullable Integer priority;

  /** 計算者（最後に計算した従業員の ID）。計算前は null。 */
  @Column(name = "calculated_by")
  protected @Nullable SnowflakeId calculatedBy;

  /** 計算日時（最後に計算した日時、INF-PR-02 #8）。計算前は null。 */
  @Column(name = "calculated_at")
  protected @Nullable LocalDateTime calculatedAt;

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
   * スコアのない要求項目を初めて評価する（UC-PR-004 基本フロー3〜5、INF-PR-02 未評価 → 評価中）。評価日時はマイクロ秒に切り捨て、
   * 作成日時・更新日時も同じ値にする。操作者の権限と要求項目の存在の検証は呼び出し側で行う。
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
    return new PriorityScore(
        id, backlogItemId, valueScore, evaluatedBy, truncateToMicros(evaluatedAt));
  }

  /**
   * 評価し直す（BUC-PR-02 アクティビティ6「評価結果の更新」）。価値スコア・評価者・評価日時・更新日時を書き換え、ID・要求項目・状態・
   * 作成日時は変えない。前回と同じ価値スコアでも評価者と評価日時を記録し直す（docs/plans/issue-1019-plan.md D9）。評価日時は
   * マイクロ秒に切り捨てる。範囲外のときは何も書き換えない。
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
    LocalDateTime truncated = truncateToMicros(newEvaluatedAt);
    this.valueScore = newValueScore;
    this.evaluatedBy = newEvaluatedBy;
    this.evaluatedAt = truncated;
    this.updatedAt = truncated;
  }

  /**
   * 優先順位の計算結果を記録する（UC-PR-008 基本フロー3・後置条件、INF-PR-02 評価済み → 未決定）。計算スコア・優先順位・計算者・
   * 計算日時・更新日時を書き換え、状態を未決定にする。未決定のスコアの計算し直しも受け付ける（docs/plans/issue-1023-plan.md M5）。
   * 価値スコア・評価者・評価日時・作成日時は変えない。計算日時はマイクロ秒に切り捨てる。入力をすべて検証してから書き換える。
   *
   * @param newCalculatedScore 計算スコア
   * @param newPriority 優先順位
   * @param newCalculatedBy 計算した従業員の ID
   * @param newCalculatedAt 計算日時
   * @throws NullPointerException 計算スコア・計算者・計算日時のいずれかが null の場合
   * @throws IllegalArgumentException 計算スコアが範囲外か小数の桁数を超える場合、または優先順位が下限より小さい場合
   */
  public void calculate(
      BigDecimal newCalculatedScore,
      int newPriority,
      SnowflakeId newCalculatedBy,
      LocalDateTime newCalculatedAt) {
    Objects.requireNonNull(newCalculatedScore, "calculatedScore");
    Objects.requireNonNull(newCalculatedBy, "calculatedBy");
    Objects.requireNonNull(newCalculatedAt, "calculatedAt");
    BigDecimal score = calculatedScoreOf(newCalculatedScore);
    validatePriority(newPriority);
    LocalDateTime truncated = truncateToMicros(newCalculatedAt);
    this.calculatedScore = score;
    this.priority = newPriority;
    this.calculatedBy = newCalculatedBy;
    this.calculatedAt = truncated;
    this.status = PriorityScoreStatus.UNDECIDED;
    this.updatedAt = truncated;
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

  /**
   * 計算スコアが {@link #CALCULATED_SCORE_MIN}〜{@link #CALCULATED_SCORE_MAX} で、小数が {@link #CALCULATED_SCORE_FRACTION_DIGITS}
   * 桁以内であることを確かめ、尺度を {@link #CALCULATED_SCORE_FRACTION_DIGITS} 桁にそろえる。桁数を超える値は丸めずに拒否する。
   *
   * @throws IllegalArgumentException 範囲外の場合、または小数の桁数を超える場合
   */
  private static BigDecimal calculatedScoreOf(BigDecimal score) {
    if (score.compareTo(new BigDecimal(CALCULATED_SCORE_MIN)) < 0
        || score.compareTo(new BigDecimal(CALCULATED_SCORE_MAX)) > 0) {
      throw new IllegalArgumentException(
          "Calculated score must be between "
              + CALCULATED_SCORE_MIN
              + " and "
              + CALCULATED_SCORE_MAX
              + " but was "
              + score);
    }
    if (score.stripTrailingZeros().scale() > CALCULATED_SCORE_FRACTION_DIGITS) {
      throw new IllegalArgumentException(
          "Calculated score must have at most "
              + CALCULATED_SCORE_FRACTION_DIGITS
              + " fraction digits");
    }
    return score.setScale(CALCULATED_SCORE_FRACTION_DIGITS, RoundingMode.UNNECESSARY);
  }

  /**
   * 優先順位が {@link #PRIORITY_MIN} 以上であることを確かめる。
   *
   * @throws IllegalArgumentException 下限より小さい場合
   */
  private static void validatePriority(int priority) {
    if (priority < PRIORITY_MIN) {
      throw new IllegalArgumentException(
          "Priority must be at least " + PRIORITY_MIN + " but was " + priority);
    }
  }

  /** PostgreSQL の timestamp が保持できるマイクロ秒精度に切り捨てる。 */
  private static LocalDateTime truncateToMicros(LocalDateTime dateTime) {
    return dateTime.truncatedTo(ChronoUnit.MICROS);
  }
}
