package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準（INF-PR-01）の単体テスト（UC-PR-001 評価基準を定義する）。
 *
 * <p>価値・Kano・リスク・コストの各カテゴリを少なくとも 1 項目含むこと（UC 制約1、代替フロー3a、BUC-PR-01 制約3）、重みの合計が
 * ちょうど 100 であること（UC 制約2）、同じ評価基準の中でカテゴリと項目名の組が重複しないこと（INF-PR-02 単一性）を、1 つの集約で
 * 検証する。重みは小数 2 桁までの 10 進数で、0 以下は受け付けない（docs/plans/issue-1016-plan.md）。最大文字数・重みの範囲・
 * 合計は EvaluationCriteria の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 *
 * <p>項目の検証を項目の生成と集約の定義のどちらで行っても拒否を観測できるよう、拒否のテストでは項目の生成も例外を確かめる
 * ラムダの中で行う。
 */
@Tag("small")
@DisplayName("評価基準の単体テスト（UC-PR-001、INF-PR-01）")
class EvaluationCriteriaTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9101L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 16, 10, 30);
  private static final String REMARKS = "四半期ごとに見直す";

  private static long nextItemId = 9201L;

  private static BigDecimal weight(String value) {
    return new BigDecimal(value);
  }

  private static EvaluationCriterionItem item(
      EvaluationCategory category, String name, String weight) {
    return EvaluationCriterionItem.define(
        SnowflakeId.of(nextItemId++), category, name, weight(weight));
  }

  /** 4 カテゴリを 1 項目ずつ含み、重みの合計が 100 の項目（40 + 20 + 25 + 15）。 */
  private static List<EvaluationCriterionItem> validItems() {
    return List.of(
        item(EvaluationCategory.VALUE, "顧客価値", "40"),
        item(EvaluationCategory.KANO, "Kano分類", "20"),
        item(EvaluationCategory.RISK, "技術リスク", "25"),
        item(EvaluationCategory.COST, "開発コスト", "15"));
  }

  private static EvaluationCriteria define(
      List<EvaluationCriterionItem> items, @Nullable String remarks) {
    return EvaluationCriteria.define(
        CRITERIA_ID, PRODUCT_ID, items, remarks, CREATED_BY, CREATED_AT);
  }

  private static EvaluationCriteria define(List<EvaluationCriterionItem> items) {
    return define(items, REMARKS);
  }

  /** 4 カテゴリを含み、重みが指定した 4 つの値の項目。 */
  private static List<EvaluationCriterionItem> itemsWithWeights(
      String value, String kano, String risk, String cost) {
    return List.of(
        item(EvaluationCategory.VALUE, "顧客価値", value),
        item(EvaluationCategory.KANO, "Kano分類", kano),
        item(EvaluationCategory.RISK, "技術リスク", risk),
        item(EvaluationCategory.COST, "開発コスト", cost));
  }

  @Nested
  @DisplayName("定義できる場合（基本フロー3〜6）")
  class Define {

    @Test
    @DisplayName("定義したとき、評価基準ID・プロダクトID・備考・定義者・定義日時を持ち、状態は定義済み、更新日時は定義日時と同じ、versionは未設定になる")
    void shouldDefineWithDefinedStatus() {
      EvaluationCriteria criteria = define(validItems());

      assertThat(criteria.getId()).isEqualTo(CRITERIA_ID);
      assertThat(criteria.getProductId()).isEqualTo(PRODUCT_ID);
      assertThat(criteria.getRemarks()).isEqualTo(REMARKS);
      assertThat(criteria.getStatus()).isEqualTo(EvaluationCriteriaStatus.DEFINED);
      assertThat(criteria.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(criteria.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(criteria.getUpdatedAt()).isEqualTo(CREATED_AT);
      assertThat(criteria.getVersion()).isNull();
    }

    @Test
    @DisplayName("定義したとき、評価項目のカテゴリ・項目名・重みを入力の順に持つ（基本フロー3・4）")
    void shouldKeepItemsInInputOrder() {
      EvaluationCriteria criteria = define(validItems());

      assertThat(criteria.getItems())
          .extracting(
              EvaluationCriterionItem::getCategory, EvaluationCriterionItem::getName)
          .containsExactly(
              tuple(EvaluationCategory.VALUE, "顧客価値"),
              tuple(EvaluationCategory.KANO, "Kano分類"),
              tuple(EvaluationCategory.RISK, "技術リスク"),
              tuple(EvaluationCategory.COST, "開発コスト"));
      assertThat(criteria.getItems())
          .extracting(EvaluationCriterionItem::getWeight)
          .usingElementComparator(BigDecimal::compareTo)
          .containsExactly(weight("40"), weight("20"), weight("25"), weight("15"));
    }

    @Test
    @DisplayName("備考を省略（null）しても定義できる（INF-PR-01 備考は任意）")
    void shouldAcceptNullRemarks() {
      assertThat(define(validItems(), null).getRemarks()).isNull();
    }

    @Test
    @DisplayName("備考が空白だけのとき、備考なし（null）として定義する（任意項目の正規化）")
    void shouldNormalizeBlankRemarksToNull() {
      assertThat(define(validItems(), "  ").getRemarks()).isNull();
    }

    @Test
    @DisplayName("1つのカテゴリに複数の評価項目を定義できる（制約1は各カテゴリを少なくとも含むこと）")
    void shouldAcceptMultipleItemsInSameCategory() {
      List<EvaluationCriterionItem> items =
          List.of(
              item(EvaluationCategory.VALUE, "顧客価値", "20"),
              item(EvaluationCategory.VALUE, "事業価値", "20"),
              item(EvaluationCategory.KANO, "Kano分類", "20"),
              item(EvaluationCategory.RISK, "技術リスク", "25"),
              item(EvaluationCategory.COST, "開発コスト", "15"));

      assertThat(define(items).getItems()).hasSize(5);
    }

    @Test
    @DisplayName("カテゴリが異なれば同じ項目名を使える（単一性はカテゴリと項目名の組、INF-PR-02）")
    void shouldAcceptSameNameInDifferentCategories() {
      List<EvaluationCriterionItem> items =
          List.of(
              item(EvaluationCategory.VALUE, "影響度", "40"),
              item(EvaluationCategory.KANO, "Kano分類", "20"),
              item(EvaluationCategory.RISK, "影響度", "25"),
              item(EvaluationCategory.COST, "開発コスト", "15"));

      assertThat(define(items).getItems()).hasSize(4);
    }

    @Test
    @DisplayName("重みの合計が小数を含めてちょうど100（100.00）のとき、定義できる（UC 制約2）")
    void shouldAcceptFractionalWeightsSummingToTotal() {
      EvaluationCriteria criteria = define(itemsWithWeights("33.33", "33.33", "33.33", "0.01"));

      assertThat(
              criteria.getItems().stream()
                  .map(EvaluationCriterionItem::getWeight)
                  .reduce(BigDecimal.ZERO, BigDecimal::add))
          .isEqualByComparingTo(new BigDecimal(EvaluationCriteria.WEIGHT_TOTAL));
    }

    @Test
    @DisplayName("重みが下限（WEIGHT_MIN）ちょうどの項目を含めて定義できる（ADR-002）")
    void shouldAcceptMinimumWeight() {
      BigDecimal min = new BigDecimal(EvaluationCriteria.WEIGHT_MIN);
      String compensating = weight("20").subtract(min).toPlainString();

      EvaluationCriteria criteria =
          define(itemsWithWeights("60", min.toPlainString(), "20", compensating));

      assertThat(criteria.getItems().get(1).getWeight()).isEqualByComparingTo(min);
    }

    @Test
    @DisplayName("項目名・備考が最大文字数ちょうどのとき、定義できる（ADR-002）")
    void shouldAcceptMaxLength() {
      String name = "あ".repeat(EvaluationCriteria.ITEM_NAME_MAX_LENGTH);
      String remarks = "い".repeat(EvaluationCriteria.REMARKS_MAX_LENGTH);
      List<EvaluationCriterionItem> items =
          List.of(
              item(EvaluationCategory.VALUE, name, "40"),
              item(EvaluationCategory.KANO, "Kano分類", "20"),
              item(EvaluationCategory.RISK, "技術リスク", "25"),
              item(EvaluationCategory.COST, "開発コスト", "15"));

      EvaluationCriteria criteria = define(items, remarks);

      assertThat(criteria.getItems().get(0).getName()).isEqualTo(name);
      assertThat(criteria.getRemarks()).isEqualTo(remarks);
    }
  }

  @Nested
  @DisplayName("必須評価項目（UC 制約1、代替フロー3a、BUC-PR-01 制約3）")
  class RequiredCategories {

    @ParameterizedTest(name = "{0} がないとき")
    @EnumSource(EvaluationCategory.class)
    @DisplayName("4カテゴリのいずれかの評価項目がないとき、重みの合計が100でもIllegalArgumentExceptionとなる")
    void shouldRejectMissingCategory(EvaluationCategory missing) {
      assertThatThrownBy(
              () -> {
                List<EvaluationCriterionItem> items = new ArrayList<>();
                List<EvaluationCategory> present =
                    Arrays.stream(EvaluationCategory.values())
                        .filter(category -> category != missing)
                        .toList();
                // 残りの 3 カテゴリで合計 100 にし、合計の検証ではなくカテゴリの検証で拒否されることを確かめる
                items.add(item(present.get(0), "項目A", "40"));
                items.add(item(present.get(1), "項目B", "30"));
                items.add(item(present.get(2), "項目C", "30"));
                define(items);
              })
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("評価項目が4件あっても、同じカテゴリだけのときはIllegalArgumentExceptionとなる（件数だけで判定しない）")
    void shouldRejectFourItemsOfSingleCategory() {
      assertThatThrownBy(
              () ->
                  define(
                      List.of(
                          item(EvaluationCategory.VALUE, "価値1", "25"),
                          item(EvaluationCategory.VALUE, "価値2", "25"),
                          item(EvaluationCategory.VALUE, "価値3", "25"),
                          item(EvaluationCategory.VALUE, "価値4", "25"))))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("評価項目が空のとき、IllegalArgumentExceptionとなる")
    void shouldRejectEmptyItems() {
      assertThatThrownBy(() -> define(List.of())).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("重みの合計は100（UC 制約2）")
  class WeightTotal {

    @Test
    @DisplayName("重みの合計が99.99のとき、IllegalArgumentExceptionとなる")
    void shouldRejectTotalBelow() {
      assertThatThrownBy(() -> define(itemsWithWeights("40", "20", "25", "14.99")))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("重みの合計が100.01のとき、IllegalArgumentExceptionとなる")
    void shouldRejectTotalAbove() {
      assertThatThrownBy(() -> define(itemsWithWeights("40", "20", "25", "15.01")))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("2進数の浮動小数点で足すと誤差が出る重みでも、10進数の合計がちょうど100なら定義できる（doubleで合計しない）")
    void shouldSumWithoutFloatingPointError() {
      // この 4 つを順に double で足すと 99.99999999999999 になり、合計がちょうど 100 にならない
      assertThat(define(itemsWithWeights("27.65", "23.59", "16.46", "32.3")).getItems())
          .hasSize(4);
    }
  }

  @Nested
  @DisplayName("各評価項目の重み（0より大きく、小数2桁まで）")
  class ItemWeight {

    @Test
    @DisplayName("重みが0の項目を含むとき、合計が100でもIllegalArgumentExceptionとなる")
    void shouldRejectZeroWeight() {
      assertThatThrownBy(() -> define(itemsWithWeights("40", "0", "30", "30")))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("重みが負数の項目を含むとき、合計が100でもIllegalArgumentExceptionとなる")
    void shouldRejectNegativeWeight() {
      assertThatThrownBy(() -> define(itemsWithWeights("60", "-10", "25", "25")))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("重みが小数の桁数（WEIGHT_FRACTION_DIGITS）を1桁超えるとき、合計が100でもIllegalArgumentExceptionとなる")
    void shouldRejectTooManyFractionDigits() {
      String tooPrecise =
          "25." + "0".repeat(EvaluationCriteria.WEIGHT_FRACTION_DIGITS) + "1";
      String compensating =
          weight("50").subtract(new BigDecimal(tooPrecise)).toPlainString();

      assertThatThrownBy(() -> define(itemsWithWeights(tooPrecise, compensating, "25", "25")))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("項目名・備考・単一性（BR-PR-01、INF-PR-02、ADR-002）")
  class NameAndRemarks {

    @Test
    @DisplayName("項目名が空・空白だけのとき、IllegalArgumentExceptionとなる（BR-PR-01 名前は必須）")
    void shouldRejectBlankName() {
      assertThatThrownBy(
              () ->
                  define(
                      List.of(
                          item(EvaluationCategory.VALUE, "", "40"),
                          item(EvaluationCategory.KANO, "Kano分類", "20"),
                          item(EvaluationCategory.RISK, "技術リスク", "25"),
                          item(EvaluationCategory.COST, "開発コスト", "15"))))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () ->
                  define(
                      List.of(
                          item(EvaluationCategory.VALUE, "  ", "40"),
                          item(EvaluationCategory.KANO, "Kano分類", "20"),
                          item(EvaluationCategory.RISK, "技術リスク", "25"),
                          item(EvaluationCategory.COST, "開発コスト", "15"))))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("項目名が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる（ADR-002）")
    void shouldRejectTooLongName() {
      String name = "あ".repeat(EvaluationCriteria.ITEM_NAME_MAX_LENGTH + 1);

      assertThatThrownBy(
              () ->
                  define(
                      List.of(
                          item(EvaluationCategory.VALUE, name, "40"),
                          item(EvaluationCategory.KANO, "Kano分類", "20"),
                          item(EvaluationCategory.RISK, "技術リスク", "25"),
                          item(EvaluationCategory.COST, "開発コスト", "15"))))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("備考が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる（ADR-002）")
    void shouldRejectTooLongRemarks() {
      String remarks = "い".repeat(EvaluationCriteria.REMARKS_MAX_LENGTH + 1);

      assertThatThrownBy(() -> define(validItems(), remarks))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("同じカテゴリに同じ項目名の評価項目が2つあるとき、重みの合計が100でもIllegalArgumentExceptionとなる（INF-PR-02 単一性）")
    void shouldRejectDuplicateCategoryAndName() {
      assertThatThrownBy(
              () ->
                  define(
                      List.of(
                          item(EvaluationCategory.VALUE, "顧客価値", "20"),
                          item(EvaluationCategory.VALUE, "顧客価値", "20"),
                          item(EvaluationCategory.KANO, "Kano分類", "20"),
                          item(EvaluationCategory.RISK, "技術リスク", "25"),
                          item(EvaluationCategory.COST, "開発コスト", "15"))))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  /**
   * 評価基準の更新（UC-PR-002 評価基準を更新する 基本フロー3・5、制約1・2、代替フロー3a）。
   *
   * <p>更新でも定義と同じ規則（4 カテゴリ必須・合計 100・カテゴリと項目名の組の一意性・各項目の重み）を満たす。評価項目は
   * カテゴリと項目名の組で既存の項目と突き合わせ、同じ組は既存の項目の重みと表示順を書き換え、新しい組は追加し、入力にない組は
   * 除く（docs/plans/issue-1017-plan.md A1）。規則に反するときは何も書き換えない。
   */
  @Nested
  @DisplayName("更新（UC-PR-002 基本フロー3・5）")
  class Update {

    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 20, 15, 45);

    private EvaluationCriteria defined() {
      return define(validItems());
    }

    /** 更新前の評価項目（カテゴリ・項目名・重み・表示順）が定義したときのまま（40・20・25・15）であることを確かめる。 */
    private void assertItemsAsDefined(EvaluationCriteria criteria) {
      assertThat(criteria.getItems())
          .extracting(
              EvaluationCriterionItem::getCategory,
              EvaluationCriterionItem::getName,
              EvaluationCriterionItem::getDisplayOrder)
          .containsExactly(
              tuple(EvaluationCategory.VALUE, "顧客価値", 0),
              tuple(EvaluationCategory.KANO, "Kano分類", 1),
              tuple(EvaluationCategory.RISK, "技術リスク", 2),
              tuple(EvaluationCategory.COST, "開発コスト", 3));
      assertThat(criteria.getItems())
          .extracting(EvaluationCriterionItem::getWeight)
          .usingElementComparator(BigDecimal::compareTo)
          .containsExactly(weight("40"), weight("20"), weight("25"), weight("15"));
      assertThat(criteria.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("カテゴリと項目名の組を変えずに重みだけを変えたとき、各項目の重みが新しい値になり、表示順は入力の順のまま（基本フロー3）")
    void shouldChangeWeightsOfSamePairs() {
      EvaluationCriteria criteria = defined();

      criteria.update(itemsWithWeights("25", "25", "25", "25"), UPDATED_AT);

      assertThat(criteria.getItems())
          .extracting(
              EvaluationCriterionItem::getCategory,
              EvaluationCriterionItem::getName,
              EvaluationCriterionItem::getDisplayOrder)
          .containsExactly(
              tuple(EvaluationCategory.VALUE, "顧客価値", 0),
              tuple(EvaluationCategory.KANO, "Kano分類", 1),
              tuple(EvaluationCategory.RISK, "技術リスク", 2),
              tuple(EvaluationCategory.COST, "開発コスト", 3));
      assertThat(criteria.getItems())
          .extracting(EvaluationCriterionItem::getWeight)
          .usingElementComparator(BigDecimal::compareTo)
          .containsExactly(weight("25"), weight("25"), weight("25"), weight("25"));
    }

    @Test
    @DisplayName("同じカテゴリと項目名の組の評価項目は、既存の評価項目（同じID）のまま重みを書き換える（組で突き合わせる、計画 A1）")
    void shouldKeepExistingItemIdentityForSamePair() {
      EvaluationCriteria criteria = defined();
      List<SnowflakeId> idsBefore =
          criteria.getItems().stream().map(EvaluationCriterionItem::getId).toList();

      criteria.update(itemsWithWeights("25", "25", "25", "25"), UPDATED_AT);

      assertThat(criteria.getItems())
          .extracting(EvaluationCriterionItem::getId)
          .containsExactlyElementsOf(idsBefore);
    }

    @Test
    @DisplayName("評価項目を追加・削除・並べ替えたとき、評価項目は入力の項目だけになり、表示順は入力の順（0始まり）になる（基本フロー3）")
    void shouldReplaceItemsWithInput() {
      EvaluationCriteria criteria = defined();
      EvaluationCriterionItem added = item(EvaluationCategory.VALUE, "事業価値", "10");

      // Kano分類を除き、事業価値を加え、順序を入れ替える
      criteria.update(
          List.of(
              item(EvaluationCategory.COST, "開発コスト", "20"),
              added,
              item(EvaluationCategory.RISK, "技術リスク", "30"),
              item(EvaluationCategory.KANO, "顧客満足", "10"),
              item(EvaluationCategory.VALUE, "顧客価値", "30")),
          UPDATED_AT);

      assertThat(criteria.getItems())
          .extracting(
              EvaluationCriterionItem::getCategory,
              EvaluationCriterionItem::getName,
              EvaluationCriterionItem::getDisplayOrder)
          .containsExactly(
              tuple(EvaluationCategory.COST, "開発コスト", 0),
              tuple(EvaluationCategory.VALUE, "事業価値", 1),
              tuple(EvaluationCategory.RISK, "技術リスク", 2),
              tuple(EvaluationCategory.KANO, "顧客満足", 3),
              tuple(EvaluationCategory.VALUE, "顧客価値", 4));
      assertThat(criteria.getItems())
          .extracting(EvaluationCriterionItem::getWeight)
          .usingElementComparator(BigDecimal::compareTo)
          .containsExactly(weight("20"), weight("10"), weight("30"), weight("10"), weight("30"));
      assertThat(criteria.getItems()).extracting(EvaluationCriterionItem::getId).contains(added.getId());
    }

    @Test
    @DisplayName("更新したとき、更新日時は渡した日時になり、ID・プロダクトID・状態（定義済み）・備考・定義者・定義日時は変わらない（制約2、INF-PR-01 更新中は定義済み→定義済み）")
    void shouldSetUpdatedAtAndKeepOtherAttributes() {
      EvaluationCriteria criteria = defined();

      criteria.update(itemsWithWeights("25", "25", "25", "25"), UPDATED_AT);

      assertThat(criteria.getUpdatedAt()).isEqualTo(UPDATED_AT);
      assertThat(criteria.getId()).isEqualTo(CRITERIA_ID);
      assertThat(criteria.getProductId()).isEqualTo(PRODUCT_ID);
      assertThat(criteria.getStatus()).isEqualTo(EvaluationCriteriaStatus.DEFINED);
      assertThat(criteria.getRemarks()).isEqualTo(REMARKS);
      assertThat(criteria.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(criteria.getCreatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("更新後も、評価項目の一覧は集約の外から変更できない")
    void shouldKeepItemsUnmodifiableAfterUpdate() {
      EvaluationCriteria criteria = defined();
      criteria.update(itemsWithWeights("25", "25", "25", "25"), UPDATED_AT);

      assertThatThrownBy(() -> criteria.getItems().clear())
          .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("重みの合計が100でないとき（100.01）、IllegalArgumentExceptionとなり、評価項目と更新日時は更新前のまま（代替フロー3a・制約1）")
    void shouldRejectWrongTotalWithoutChange() {
      EvaluationCriteria criteria = defined();

      assertThatThrownBy(
              () -> criteria.update(itemsWithWeights("25", "25", "25", "25.01"), UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertItemsAsDefined(criteria);
    }

    @Test
    @DisplayName("必須カテゴリ（コスト）の評価項目がないとき、重みの合計が100でもIllegalArgumentExceptionとなり、何も変わらない（BUC-PR-01 制約3）")
    void shouldRejectMissingCategoryWithoutChange() {
      EvaluationCriteria criteria = defined();

      assertThatThrownBy(
              () ->
                  criteria.update(
                      List.of(
                          item(EvaluationCategory.VALUE, "顧客価値", "40"),
                          item(EvaluationCategory.KANO, "Kano分類", "30"),
                          item(EvaluationCategory.RISK, "技術リスク", "30")),
                      UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertItemsAsDefined(criteria);
    }

    @Test
    @DisplayName("同じカテゴリに同じ項目名の評価項目が2つあるとき、IllegalArgumentExceptionとなり、何も変わらない（INF-PR-02 単一性）")
    void shouldRejectDuplicateCategoryAndNameWithoutChange() {
      EvaluationCriteria criteria = defined();

      assertThatThrownBy(
              () ->
                  criteria.update(
                      List.of(
                          item(EvaluationCategory.VALUE, "顧客価値", "20"),
                          item(EvaluationCategory.VALUE, "顧客価値", "20"),
                          item(EvaluationCategory.KANO, "Kano分類", "20"),
                          item(EvaluationCategory.RISK, "技術リスク", "25"),
                          item(EvaluationCategory.COST, "開発コスト", "15")),
                      UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertItemsAsDefined(criteria);
    }

    @Test
    @DisplayName("評価項目が空のとき、IllegalArgumentExceptionとなり、何も変わらない")
    void shouldRejectEmptyItemsWithoutChange() {
      EvaluationCriteria criteria = defined();

      assertThatThrownBy(() -> criteria.update(List.of(), UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertItemsAsDefined(criteria);
    }

    @Test
    @DisplayName("評価項目・更新日時がnullのとき、NullPointerExceptionとなる")
    void shouldRejectNullArguments() {
      EvaluationCriteria criteria = defined();
      List<EvaluationCriterionItem> items = itemsWithWeights("25", "25", "25", "25");

      assertThatThrownBy(() -> criteria.update(null, UPDATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> criteria.update(items, null))
          .isInstanceOf(NullPointerException.class);
    }
  }
}
