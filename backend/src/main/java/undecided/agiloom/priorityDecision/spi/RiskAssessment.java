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
 * 要求項目のリスク評価結果（INF-PR-04、UC-PR-006 リスクを評価する）。
 *
 * <p>要求項目はバックログアイテム（requirementBacklog の管理対象）で、ID で参照する。1 つの要求項目にリスク評価結果は 1 つだけで、
 * 評価し直すと同じ評価結果を更新する（BUC-PR-02 アクティビティ6、docs/plans/issue-1021-plan.md M7）。評価した担当者と日時を記録する
 * （BUC-PR-02 制約2、M8）。リスク内容・備考・状態は UC-PR-006 の入力にないため持たない（M2・M6）。優先順位スコア
 * （{@link PriorityScore}）とは別に持つ（M10）。
 *
 * <p>リスクレベルは必須（UC-PR-006 代替フロー4a・制約1）。発生確率と影響度は任意で、値があるときだけ範囲と小数の桁数を検証し、小数
 * {@link #FRACTION_DIGITS} 桁の尺度にそろえて持つ（M3・M4。DB の NUMERIC と往復しても表記が変わらないようにする）。日時は集約に
 * セットする時点でマイクロ秒に切り捨てる。PostgreSQL の timestamp はマイクロ秒までしか保持しないため、DB の往復で応答・イベントの
 * 日時が保存した値と食い違うのを防ぐ。範囲・桁数・最大文字数は以下の定数を正とし、検証・列定義・API の検証・テストはこの定数を
 * 参照する（ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "risk_assessments",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_risk_assessments_backlog_item",
          columnNames = {"backlog_item_id"})
    })
@Getter
public class RiskAssessment {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected RiskAssessment() {}

  /** リスクレベル（risk_level）コード値の最大文字数（VARCHAR(20)、docs/plans/issue-1021-plan.md M4）。 */
  public static final int RISK_LEVEL_MAX_LENGTH = 20;

  /** 発生確率の下限（INF-PR-04 0〜1）。 */
  public static final String PROBABILITY_MIN = "0.00";

  /** 発生確率の上限（INF-PR-04 0〜1）。 */
  public static final String PROBABILITY_MAX = "1.00";

  /** 発生確率の整数部の桁数（NUMERIC(3,2)、M4）。 */
  public static final int PROBABILITY_INTEGER_DIGITS = 1;

  /** 影響度の下限（INF-PR-04 1〜10）。 */
  public static final String IMPACT_MIN = "1.00";

  /** 影響度の上限（INF-PR-04 1〜10）。 */
  public static final String IMPACT_MAX = "10.00";

  /** 影響度の整数部の桁数（NUMERIC(4,2)、M4）。 */
  public static final int IMPACT_INTEGER_DIGITS = 2;

  /** 発生確率・影響度の小数部の桁数（M4）。 */
  public static final int FRACTION_DIGITS = 2;

  /** リスク評価結果の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 評価した要求項目（バックログアイテム）の ID。一意制約により要求項目ごとに 1 つだけ持つ。 */
  @Column(name = "backlog_item_id", nullable = false, updatable = false)
  protected SnowflakeId backlogItemId;

  /** リスクレベル。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "risk_level", nullable = false, length = RISK_LEVEL_MAX_LENGTH)
  protected RiskLevel riskLevel;

  /** 発生確率（任意）。 */
  @Column(
      name = "probability",
      precision = PROBABILITY_INTEGER_DIGITS + FRACTION_DIGITS,
      scale = FRACTION_DIGITS)
  protected @Nullable BigDecimal probability;

  /** 影響度（任意）。 */
  @Column(
      name = "impact",
      precision = IMPACT_INTEGER_DIGITS + FRACTION_DIGITS,
      scale = FRACTION_DIGITS)
  protected @Nullable BigDecimal impact;

  /** 評価者（最後に評価した従業員の ID）。 */
  @Column(name = "evaluated_by", nullable = false)
  protected SnowflakeId evaluatedBy;

  /** 評価日時（最後に評価した日時、マイクロ秒精度）。 */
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

  private RiskAssessment(
      SnowflakeId id,
      SnowflakeId backlogItemId,
      RiskLevel riskLevel,
      @Nullable BigDecimal probability,
      @Nullable BigDecimal impact,
      SnowflakeId evaluatedBy,
      LocalDateTime evaluatedAt) {
    this.id = id;
    this.backlogItemId = backlogItemId;
    this.riskLevel = riskLevel;
    this.probability = probability;
    this.impact = impact;
    this.evaluatedBy = evaluatedBy;
    this.evaluatedAt = evaluatedAt;
    this.createdAt = evaluatedAt;
    this.updatedAt = evaluatedAt;
  }

  /**
   * リスク評価結果のない要求項目を初めて評価する（UC-PR-006 基本フロー3〜6）。評価日時はマイクロ秒に切り捨て、作成日時・更新日時も
   * 同じ値にする。操作者の権限と要求項目の存在の検証は呼び出し側で行う。
   *
   * @param id リスク評価結果の ID
   * @param backlogItemId 評価する要求項目（バックログアイテム）の ID
   * @param riskLevel リスクレベル
   * @param probability 発生確率（任意。{@link #PROBABILITY_MIN} 以上 {@link #PROBABILITY_MAX} 以下、小数 {@link
   *     #FRACTION_DIGITS} 桁まで）
   * @param impact 影響度（任意。{@link #IMPACT_MIN} 以上 {@link #IMPACT_MAX} 以下、小数 {@link #FRACTION_DIGITS} 桁まで）
   * @param evaluatedBy 評価した従業員の ID
   * @param evaluatedAt 評価日時
   * @return 評価済みのリスク評価結果
   * @throws NullPointerException 発生確率・影響度以外の引数のいずれかが null の場合
   * @throws IllegalArgumentException 発生確率・影響度が範囲外の場合、または小数の桁数を超える場合
   */
  public static RiskAssessment evaluate(
      SnowflakeId id,
      SnowflakeId backlogItemId,
      RiskLevel riskLevel,
      @Nullable BigDecimal probability,
      @Nullable BigDecimal impact,
      SnowflakeId evaluatedBy,
      LocalDateTime evaluatedAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(backlogItemId, "backlogItemId");
    Objects.requireNonNull(riskLevel, "riskLevel");
    Objects.requireNonNull(evaluatedBy, "evaluatedBy");
    Objects.requireNonNull(evaluatedAt, "evaluatedAt");
    return new RiskAssessment(
        id,
        backlogItemId,
        riskLevel,
        probabilityOf(probability),
        impactOf(impact),
        evaluatedBy,
        truncateToMicros(evaluatedAt));
  }

  /**
   * 評価し直す（BUC-PR-02 アクティビティ6「評価結果の更新」）。リスクレベル・発生確率・影響度・評価者・評価日時・更新日時を書き換え、
   * ID・要求項目・作成日時は変えない。本文全体の置き換えとして扱い、省略した発生確率・影響度は null にする
   * （docs/plans/issue-1021-plan.md の設計判断）。前回と同じ値でも評価者と評価日時を記録し直す。評価日時はマイクロ秒に切り捨てる。
   * 入力をすべて検証してから書き換える。
   *
   * @param newRiskLevel リスクレベル
   * @param newProbability 発生確率（任意）
   * @param newImpact 影響度（任意）
   * @param newEvaluatedBy 評価した従業員の ID
   * @param newEvaluatedAt 評価日時
   * @throws NullPointerException リスクレベル・評価者・評価日時が null の場合
   * @throws IllegalArgumentException 発生確率・影響度が範囲外の場合、または小数の桁数を超える場合
   */
  public void reevaluate(
      RiskLevel newRiskLevel,
      @Nullable BigDecimal newProbability,
      @Nullable BigDecimal newImpact,
      SnowflakeId newEvaluatedBy,
      LocalDateTime newEvaluatedAt) {
    Objects.requireNonNull(newRiskLevel, "riskLevel");
    Objects.requireNonNull(newEvaluatedBy, "evaluatedBy");
    Objects.requireNonNull(newEvaluatedAt, "evaluatedAt");
    BigDecimal probability = probabilityOf(newProbability);
    BigDecimal impact = impactOf(newImpact);
    LocalDateTime truncated = truncateToMicros(newEvaluatedAt);
    this.riskLevel = newRiskLevel;
    this.probability = probability;
    this.impact = impact;
    this.evaluatedBy = newEvaluatedBy;
    this.evaluatedAt = truncated;
    this.updatedAt = truncated;
  }

  /** 発生確率を検証し、小数 {@link #FRACTION_DIGITS} 桁の尺度にそろえる。省略（null）はそのまま返す。 */
  private static @Nullable BigDecimal probabilityOf(@Nullable BigDecimal probability) {
    return probability == null
        ? null
        : normalized(probability, "Probability", PROBABILITY_MIN, PROBABILITY_MAX);
  }

  /** 影響度を検証し、小数 {@link #FRACTION_DIGITS} 桁の尺度にそろえる。省略（null）はそのまま返す。 */
  private static @Nullable BigDecimal impactOf(@Nullable BigDecimal impact) {
    return impact == null ? null : normalized(impact, "Impact", IMPACT_MIN, IMPACT_MAX);
  }

  /**
   * 値が下限以上・上限以下で、小数が {@link #FRACTION_DIGITS} 桁以内であることを確かめ、尺度を {@link #FRACTION_DIGITS} 桁にそろえる。
   * 桁数を超える値は丸めずに拒否する。
   *
   * @throws IllegalArgumentException 範囲外の場合、または小数の桁数を超える場合
   */
  private static BigDecimal normalized(BigDecimal value, String name, String min, String max) {
    if (value.compareTo(new BigDecimal(min)) < 0 || value.compareTo(new BigDecimal(max)) > 0) {
      throw new IllegalArgumentException(name + " must be between " + min + " and " + max);
    }
    if (value.stripTrailingZeros().scale() > FRACTION_DIGITS) {
      throw new IllegalArgumentException(
          name + " must have at most " + FRACTION_DIGITS + " fraction digits");
    }
    return value.setScale(FRACTION_DIGITS, RoundingMode.UNNECESSARY);
  }

  /** PostgreSQL の timestamp が保持できるマイクロ秒精度に切り捨てる。 */
  private static LocalDateTime truncateToMicros(LocalDateTime dateTime) {
    return dateTime.truncatedTo(ChronoUnit.MICROS);
  }
}
