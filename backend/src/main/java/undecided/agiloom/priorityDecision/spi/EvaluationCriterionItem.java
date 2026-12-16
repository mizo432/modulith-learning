package undecided.agiloom.priorityDecision.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import lombok.Getter;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準の評価項目（INF-PR-02 評価基準の name・category・weight、UC-PR-001 基本フロー3・4）。
 *
 * <p>{@link EvaluationCriteria} 集約の一部で、評価基準と一緒に保存する。項目名とカテゴリは必須（BR-PR-01）。重みは小数 2 桁までの
 * 10 進数で、0 より大きい（docs/plans/issue-1016-plan.md）。同じ評価基準の中でカテゴリと項目名の組は一意（INF-PR-02 単一性）。
 * 項目をまたぐ規則（必須カテゴリ・重みの合計）は集約が検証する。最大文字数・重みの範囲は {@link EvaluationCriteria} の定数を正とする
 * （ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "evaluation_criterion_items",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_evaluation_criterion_items_category_name",
          columnNames = {"evaluation_criteria_id", "category", "name"})
    })
@Getter
public class EvaluationCriterionItem {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected EvaluationCriterionItem() {}

  /** 評価項目の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 評価カテゴリ（必須、VAR-PR-02）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = EvaluationCriteria.CATEGORY_MAX_LENGTH)
  protected EvaluationCategory category;

  /** 項目名（必須、BR-PR-01）。 */
  @Column(nullable = false, updatable = false, length = EvaluationCriteria.ITEM_NAME_MAX_LENGTH)
  protected String name;

  /** 重み（必須。小数 2 桁までの 10 進数、0 より大きい）。 */
  @Column(
      nullable = false,
      precision = EvaluationCriteria.WEIGHT_INTEGER_DIGITS + EvaluationCriteria.WEIGHT_FRACTION_DIGITS,
      scale = EvaluationCriteria.WEIGHT_FRACTION_DIGITS)
  protected BigDecimal weight;

  /** 評価基準の中での表示順（入力の順、0 始まり）。集約に加えたときに決まる。 */
  @Column(name = "display_order", nullable = false)
  protected int displayOrder;

  private EvaluationCriterionItem(
      SnowflakeId id, EvaluationCategory category, String name, BigDecimal weight) {
    this.id = id;
    this.category = category;
    this.name = name;
    this.weight = weight;
  }

  /**
   * 評価項目を定義する（UC-PR-001 基本フロー3・4）。重みは小数 2 桁にそろえて持つ。表示順は {@link EvaluationCriteria} に加えたときに
   * 決まる。
   *
   * @param id 評価項目の ID
   * @param category 評価カテゴリ
   * @param name 項目名
   * @param weight 重み（{@link EvaluationCriteria#WEIGHT_MIN} 以上 {@link EvaluationCriteria#WEIGHT_MAX} 以下、小数
   *     {@link EvaluationCriteria#WEIGHT_FRACTION_DIGITS} 桁まで）
   * @return 評価項目
   * @throws NullPointerException 引数のいずれかが null の場合
   * @throws IllegalArgumentException 項目名が空白の場合、最大文字数を超える場合、重みが範囲外の場合、小数の桁数を超える場合
   */
  public static EvaluationCriterionItem define(
      SnowflakeId id, EvaluationCategory category, String name, BigDecimal weight) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(category, "category");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(weight, "weight");
    validateName(name);
    validateWeight(weight);
    return new EvaluationCriterionItem(
        id,
        category,
        name,
        weight.setScale(EvaluationCriteria.WEIGHT_FRACTION_DIGITS, RoundingMode.UNNECESSARY));
  }

  /**
   * 重みを書き換える（UC-PR-002 基本フロー3）。{@link EvaluationCriteria} が更新で同じ組の既存の項目に、{@link #define} で検証済みの
   * 入力の重みを移すときだけ呼ぶ。
   */
  void changeWeightTo(BigDecimal weight) {
    this.weight = weight;
  }

  /** 集約の中での表示順を決める。{@link EvaluationCriteria} が項目を加えるとき・更新で並べ直すときだけ呼ぶ。 */
  void placeAt(int displayOrder) {
    this.displayOrder = displayOrder;
  }

  /**
   * 項目名を検証する（BR-PR-01 名前は必須、ADR-002）。
   *
   * @throws IllegalArgumentException 空白だけの場合、または最大文字数を超える場合
   */
  private static void validateName(String name) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Evaluation item name is required");
    }
    if (name.length() > EvaluationCriteria.ITEM_NAME_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Evaluation item name must be at most "
              + EvaluationCriteria.ITEM_NAME_MAX_LENGTH
              + " characters");
    }
  }

  /**
   * 重みを検証する。0 以下の重みは評価に効かず必須カテゴリ（UC-PR-001 制約1）の意味をなくすため受け付けない。
   *
   * @throws IllegalArgumentException 範囲外の場合、または小数の桁数を超える場合
   */
  private static void validateWeight(BigDecimal weight) {
    if (weight.compareTo(new BigDecimal(EvaluationCriteria.WEIGHT_MIN)) < 0
        || weight.compareTo(new BigDecimal(EvaluationCriteria.WEIGHT_MAX)) > 0) {
      throw new IllegalArgumentException(
          "Evaluation item weight must be between "
              + EvaluationCriteria.WEIGHT_MIN
              + " and "
              + EvaluationCriteria.WEIGHT_MAX);
    }
    if (weight.stripTrailingZeros().scale() > EvaluationCriteria.WEIGHT_FRACTION_DIGITS) {
      throw new IllegalArgumentException(
          "Evaluation item weight must have at most "
              + EvaluationCriteria.WEIGHT_FRACTION_DIGITS
              + " fraction digits");
    }
  }
}
