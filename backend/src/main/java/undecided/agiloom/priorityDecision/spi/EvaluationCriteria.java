package undecided.agiloom.priorityDecision.spi;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位付けの評価基準（INF-PR-01、UC-PR-001 評価基準を定義する）。
 *
 * <p>プロダクトごとに 1 つだけ定義する（UC-PR-001 前置条件「評価基準が未定義であること」、docs/plans/issue-1016-plan.md）。
 * プロダクトは他モジュール（productDiscovery）の管理対象のため ID で参照する。評価項目（{@link EvaluationCriterionItem}）を 1 つの
 * 集約にまとめ、項目をまたぐ規則を定義と更新（UC-PR-002）のときに検証する。
 *
 * <ul>
 *   <li>価値・Kano・リスク・コストの各カテゴリの評価項目を少なくとも 1 つ含む（UC-PR-001 制約1、BUC-PR-01 制約3）
 *   <li>重みの合計がちょうど {@link #WEIGHT_TOTAL}（UC-PR-001 制約2）。10 進数で合計し、2 進数の浮動小数点は使わない
 *   <li>カテゴリと項目名の組が重複しない（INF-PR-02 単一性）
 * </ul>
 *
 * <p>状態は定義済みだけを持つ（未定義は評価基準がないことで表す）。項目の最大文字数・重みの範囲は以下の定数を正とし、検証・列定義・
 * API の検証・テストはこの定数を参照する（ADR-002）。項目辞書・物理データモデルに定義がないため値は計画で決めた（issue-1016-plan.md）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "evaluation_criteria",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_evaluation_criteria_product",
          columnNames = {"product_id"})
    })
@Getter
public class EvaluationCriteria {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected EvaluationCriteria() {}

  /** 評価項目名の最大文字数。 */
  public static final int ITEM_NAME_MAX_LENGTH = 100;

  /** 備考の最大文字数。 */
  public static final int REMARKS_MAX_LENGTH = 1000;

  /** 評価基準の更新の変更理由の最大文字数（UC-PR-002 制約2。項目辞書に定義がないため備考と同じ桁数にした、issue-1017-plan.md）。 */
  public static final int CHANGE_REASON_MAX_LENGTH = 1000;

  /** 評価カテゴリ（category）コード値の最大文字数。 */
  public static final int CATEGORY_MAX_LENGTH = 20;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** 評価項目の重みの下限（0 より大きい最小の値）。Bean Validation の注釈から参照するため文字列で持つ。 */
  public static final String WEIGHT_MIN = "0.01";

  /** 評価項目の重みの上限。Bean Validation の注釈から参照するため文字列で持つ。 */
  public static final String WEIGHT_MAX = "100.00";

  /** 重みの合計（100%、UC-PR-001 制約2）。 */
  public static final int WEIGHT_TOTAL = 100;

  /** 重みの整数部の最大桁数。 */
  public static final int WEIGHT_INTEGER_DIGITS = 3;

  /** 重みの小数部の最大桁数。 */
  public static final int WEIGHT_FRACTION_DIGITS = 2;

  /** 評価基準の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 評価基準を定義したプロダクトの ID。一意制約によりプロダクトごとに 1 つだけ定義できる。 */
  @Column(name = "product_id", nullable = false, updatable = false)
  protected SnowflakeId productId;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected EvaluationCriteriaStatus status;

  /** 備考（任意、INF-PR-01）。 */
  @Column(length = REMARKS_MAX_LENGTH)
  protected @Nullable String remarks;

  /** 評価項目（入力の順）。応答で常に使うため、評価基準と一緒に読み込む。 */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @JoinColumn(name = "evaluation_criteria_id", nullable = false, updatable = false)
  @OrderBy("displayOrder")
  protected List<EvaluationCriterionItem> items = new ArrayList<>();

  /** 定義者（定義した従業員の ID）。 */
  @Column(name = "created_by", nullable = false, updatable = false)
  protected SnowflakeId createdBy;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 定義日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private EvaluationCriteria(
      SnowflakeId id,
      SnowflakeId productId,
      List<EvaluationCriterionItem> items,
      @Nullable String remarks,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    this.id = id;
    this.productId = productId;
    this.status = EvaluationCriteriaStatus.DEFINED;
    this.remarks = remarks;
    for (EvaluationCriterionItem item : items) {
      item.placeAt(this.items.size());
      this.items.add(item);
    }
    this.createdBy = createdBy;
    // PostgreSQL の timestamp はマイクロ秒までしか保持しないため、DB 往復で値が変わらないよう切り捨てる
    this.createdAt = createdAt.truncatedTo(ChronoUnit.MICROS);
    this.updatedAt = this.createdAt;
  }

  /**
   * 評価基準を定義する（UC-PR-001 基本フロー3〜6）。状態は定義済みになり、更新日時は定義日時になる。評価項目は入力の順に持つ。
   * 操作者の権限と、プロダクトに評価基準が未定義であることの検証は呼び出し側で行う。
   *
   * @param id 評価基準の ID
   * @param productId 評価基準を定義するプロダクトの ID
   * @param items 評価項目（入力の順）
   * @param remarks 備考（任意。空白だけなら未入力として扱う）
   * @param createdBy 定義した従業員の ID
   * @param createdAt 定義日時
   * @return 定義済みの評価基準
   * @throws NullPointerException 備考以外の引数のいずれかが null の場合
   * @throws IllegalArgumentException 評価項目がない場合、必須カテゴリの評価項目がない場合、重みの合計が {@link #WEIGHT_TOTAL} でない
   *     場合、カテゴリと項目名の組が重複する場合、備考が最大文字数を超える場合
   */
  public static EvaluationCriteria define(
      SnowflakeId id,
      SnowflakeId productId,
      List<EvaluationCriterionItem> items,
      @Nullable String remarks,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(productId, "productId");
    Objects.requireNonNull(items, "items");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(createdAt, "createdAt");
    validateItems(items);
    return new EvaluationCriteria(
        id, productId, items, normalizeRemarks(remarks), createdBy, createdAt);
  }

  /**
   * 評価基準の評価項目と重みを更新する（UC-PR-002 基本フロー3・5）。定義と同じ規則（必須カテゴリ・カテゴリと項目名の組の一意性・
   * 重みの合計）を、評価項目を書き換える前に検証する。状態は定義済みのまま（INF-PR-01「更新中」は定義済み→定義済み）で、
   * プロダクト・備考・定義者・定義日時は変えない。
   *
   * <p>評価項目はカテゴリと項目名の組で既存の項目と突き合わせる。同じ組の既存の項目は ID を保ったまま重みと表示順を書き換え、
   * 新しい組は入力の項目を加え、入力にない組は除く。Hibernate は flush のときに INSERT を DELETE より先に実行するため、全件を
   * 入れ替えると同じ組を残す更新が一意制約（uk_evaluation_criterion_items_category_name）に違反する（issue-1017-plan.md A1）。
   * 操作者の権限と変更理由の検証は呼び出し側で行う。
   *
   * @param newItems 更新後の評価項目（入力の順）
   * @param updatedAt 更新日時
   * @throws NullPointerException 引数のいずれかが null の場合
   * @throws IllegalArgumentException 評価項目がない場合、必須カテゴリの評価項目がない場合、重みの合計が {@link #WEIGHT_TOTAL} でない
   *     場合、カテゴリと項目名の組が重複する場合
   */
  public void update(List<EvaluationCriterionItem> newItems, LocalDateTime updatedAt) {
    Objects.requireNonNull(newItems, "newItems");
    Objects.requireNonNull(updatedAt, "updatedAt");
    validateItems(newItems);

    Map<CategoryAndName, EvaluationCriterionItem> existing = new HashMap<>();
    items.forEach(item -> existing.put(CategoryAndName.of(item), item));
    List<EvaluationCriterionItem> replaced = new ArrayList<>();
    for (EvaluationCriterionItem newItem : newItems) {
      EvaluationCriterionItem kept = existing.get(CategoryAndName.of(newItem));
      EvaluationCriterionItem item = kept == null ? newItem : kept;
      if (kept != null) {
        kept.changeWeightTo(newItem.getWeight());
      }
      item.placeAt(replaced.size());
      replaced.add(item);
    }
    // orphanRemoval により、入力にない組の項目だけが削除される
    items.clear();
    items.addAll(replaced);
    this.updatedAt = updatedAt.truncatedTo(ChronoUnit.MICROS);
  }

  /** 評価項目を入力の順で返す。集約の外から項目を加え・除けないよう、変更できない一覧で返す。 */
  public List<EvaluationCriterionItem> getItems() {
    return Collections.unmodifiableList(items);
  }

  /**
   * 評価項目をまたぐ規則（必須カテゴリ・カテゴリと項目名の組の一意性・重みの合計）を検証する。
   *
   * @throws IllegalArgumentException いずれかの規則に反する場合
   */
  private static void validateItems(List<EvaluationCriterionItem> items) {
    validateRequiredCategories(items);
    validateUniqueCategoryAndName(items);
    validateWeightTotal(items);
  }

  /**
   * 価値・Kano・リスク・コストの各カテゴリの評価項目があることを検証する（UC-PR-001 制約1・代替フロー3a、BUC-PR-01 制約3）。件数では
   * なくカテゴリの集合で判定する。
   *
   * @throws IllegalArgumentException 評価項目がない場合、またはいずれかのカテゴリの評価項目がない場合
   */
  private static void validateRequiredCategories(List<EvaluationCriterionItem> items) {
    Set<EvaluationCategory> missing = EnumSet.allOf(EvaluationCategory.class);
    items.forEach(item -> missing.remove(item.getCategory()));
    if (!missing.isEmpty()) {
      throw new IllegalArgumentException(
          "Evaluation items must include categories: "
              + Arrays.toString(missing.toArray(EvaluationCategory[]::new)));
    }
  }

  /**
   * 同じ評価基準の中でカテゴリと項目名の組が重複しないことを検証する（INF-PR-02 単一性）。カテゴリが異なれば同じ項目名を使える。
   *
   * @throws IllegalArgumentException 組が重複する場合
   */
  private static void validateUniqueCategoryAndName(List<EvaluationCriterionItem> items) {
    Set<CategoryAndName> seen = new HashSet<>();
    for (EvaluationCriterionItem item : items) {
      if (!seen.add(CategoryAndName.of(item))) {
        throw new IllegalArgumentException(
            "Evaluation item is duplicated: category "
                + item.getCategory()
                + ", name "
                + item.getName());
      }
    }
  }

  /**
   * 重みの合計がちょうど {@link #WEIGHT_TOTAL} であることを検証する（UC-PR-001 制約2）。
   *
   * @throws IllegalArgumentException 合計が {@link #WEIGHT_TOTAL} でない場合
   */
  private static void validateWeightTotal(List<EvaluationCriterionItem> items) {
    BigDecimal total =
        items.stream().map(EvaluationCriterionItem::getWeight).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (total.compareTo(BigDecimal.valueOf(WEIGHT_TOTAL)) != 0) {
      throw new IllegalArgumentException(
          "Total weight of evaluation items must be " + WEIGHT_TOTAL + " but was " + total.toPlainString());
    }
  }

  /**
   * 備考を正規化する。空白だけなら未入力として null にする。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  private static @Nullable String normalizeRemarks(@Nullable String remarks) {
    String normalized = remarks == null || remarks.isBlank() ? null : remarks;
    if (normalized != null && normalized.length() > REMARKS_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Remarks must be at most " + REMARKS_MAX_LENGTH + " characters");
    }
    return normalized;
  }

  /** 単一性（INF-PR-02）の判定と、更新のときの既存の項目との突き合わせに使うカテゴリと項目名の組。 */
  private record CategoryAndName(EvaluationCategory category, String name) {

    static CategoryAndName of(EvaluationCriterionItem item) {
      return new CategoryAndName(item.getCategory(), item.getName());
    }
  }
}
