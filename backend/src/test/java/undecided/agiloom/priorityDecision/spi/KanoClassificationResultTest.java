package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano 分類結果（INF-PR-03）の単体テスト（UC-PR-005 Kano分類を行う）。
 *
 * <p>1 つの要求項目（バックログアイテム）に Kano 分類結果は 1 つだけで（INF-PR-03 単一性、BR-PR-03）、分類し直すと同じ分類結果を
 * 更新する（INF-PR-03 状態「分類済み → 分類済み」、BUC-PR-02 アクティビティ6）。評価した担当者と日時を記録する（BUC-PR-02 制約2）。
 * 同じカテゴリで分類し直しても評価者と評価日時を記録し直す（docs/plans/issue-1020-plan.md D8）。日時は集約にセットする時点で
 * マイクロ秒に切り捨てる（spec1020-task.md 実装方針、D10。PostgreSQL の timestamp はマイクロ秒までしか保持しない）。
 */
@Tag("small")
@DisplayName("Kano分類結果の単体テスト（UC-PR-005、INF-PR-03）")
class KanoClassificationResultTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RESULT_ID = SnowflakeId.of(9401L);
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId FIRST_EVALUATOR = SnowflakeId.of(8001L);
  private static final SnowflakeId SECOND_EVALUATOR = SnowflakeId.of(8002L);
  private static final LocalDateTime FIRST_AT = LocalDateTime.of(2026, 12, 20, 10, 30);
  private static final LocalDateTime SECOND_AT = LocalDateTime.of(2026, 12, 21, 15, 45);

  /** マイクロ秒より細かい値（ナノ秒）を含む日時。 */
  private static final LocalDateTime FIRST_AT_WITH_NANOS =
      LocalDateTime.of(2026, 12, 20, 10, 30, 15, 123_456_789);

  private static final LocalDateTime SECOND_AT_WITH_NANOS =
      LocalDateTime.of(2026, 12, 21, 15, 45, 30, 987_654_321);

  private static KanoClassificationResult classified(KanoCategory category) {
    return KanoClassificationResult.classify(
        RESULT_ID, BACKLOG_ITEM_ID, category, FIRST_EVALUATOR, FIRST_AT);
  }

  @Test
  @DisplayName("Kanoカテゴリ列の最大文字数の定数は20（項目辞書 2.8 Kano分類 VARCHAR(20)、docs/plans/issue-1020-plan.md D6）")
  void shouldDefineKanoCategoryMaxLength() {
    assertThat(KanoClassificationResult.KANO_CATEGORY_MAX_LENGTH).isEqualTo(20);
  }

  @Nested
  @DisplayName("初めての分類（classify、基本フロー3〜5、INF-PR-03 未分類→分類済み）")
  class Classify {

    @Test
    @DisplayName("分類したとき、ID・要求項目ID・Kanoカテゴリ・評価者・評価日時を持つ（INF-PR-03 属性、BUC-PR-02 制約2）")
    void shouldCreateClassificationResult() {
      KanoClassificationResult result = classified(KanoCategory.ATTRACTIVE);

      assertThat(result.getId()).isEqualTo(RESULT_ID);
      assertThat(result.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(result.getKanoCategory()).isEqualTo(KanoCategory.ATTRACTIVE);
      assertThat(result.getEvaluatedBy()).isEqualTo(FIRST_EVALUATOR);
      assertThat(result.getEvaluatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("分類したとき、作成日時と更新日時は評価日時になり、versionは保存前のためnullのまま")
    void shouldSetTimestampsToEvaluatedAt() {
      KanoClassificationResult result = classified(KanoCategory.ATTRACTIVE);

      assertThat(result.getCreatedAt()).isEqualTo(FIRST_AT);
      assertThat(result.getUpdatedAt()).isEqualTo(FIRST_AT);
      assertThat(result.getVersion()).isNull();
    }

    @Test
    @DisplayName("5つのKanoカテゴリのどれでも分類できる（UC-PR-005 制約1）")
    void shouldAcceptAllCategories() {
      for (KanoCategory category : KanoCategory.values()) {
        assertThat(classified(category).getKanoCategory()).isEqualTo(category);
      }
    }

    @Test
    @DisplayName("評価日時がナノ秒を含むとき、評価日時・作成日時・更新日時はマイクロ秒に切り捨てた値になる（D10）")
    void shouldTruncateEvaluatedAtToMicros() {
      KanoClassificationResult result =
          KanoClassificationResult.classify(
              RESULT_ID,
              BACKLOG_ITEM_ID,
              KanoCategory.ATTRACTIVE,
              FIRST_EVALUATOR,
              FIRST_AT_WITH_NANOS);

      LocalDateTime expected = FIRST_AT_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
      assertThat(expected.getNano()).isEqualTo(123_456_000);
      assertThat(result.getEvaluatedAt()).isEqualTo(expected);
      assertThat(result.getCreatedAt()).isEqualTo(expected);
      assertThat(result.getUpdatedAt()).isEqualTo(expected);
    }

    @Test
    @DisplayName("ID・要求項目ID・Kanoカテゴリ・評価者・評価日時のいずれかがnullのとき、NullPointerExceptionとなる（INF-PR-03 必須属性、代替フロー3a）")
    void shouldRejectNullArguments() {
      assertThatThrownBy(
              () ->
                  KanoClassificationResult.classify(
                      null, BACKLOG_ITEM_ID, KanoCategory.ATTRACTIVE, FIRST_EVALUATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  KanoClassificationResult.classify(
                      RESULT_ID, null, KanoCategory.ATTRACTIVE, FIRST_EVALUATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  KanoClassificationResult.classify(
                      RESULT_ID, BACKLOG_ITEM_ID, null, FIRST_EVALUATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  KanoClassificationResult.classify(
                      RESULT_ID, BACKLOG_ITEM_ID, KanoCategory.ATTRACTIVE, null, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  KanoClassificationResult.classify(
                      RESULT_ID, BACKLOG_ITEM_ID, KanoCategory.ATTRACTIVE, FIRST_EVALUATOR, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("分類し直し（reclassify、INF-PR-03 分類済み→分類済み、BUC-PR-02 アクティビティ6・制約2）")
  class Reclassify {

    @Test
    @DisplayName("分類し直したとき、同じ分類結果（ID・要求項目ID）のままKanoカテゴリ・評価者・評価日時・更新日時が新しい値になり、作成日時は変わらない")
    void shouldUpdateSameResult() {
      KanoClassificationResult result = classified(KanoCategory.ATTRACTIVE);

      result.reclassify(KanoCategory.MUST_BE, SECOND_EVALUATOR, SECOND_AT);

      assertThat(result.getId()).isEqualTo(RESULT_ID);
      assertThat(result.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(result.getKanoCategory()).isEqualTo(KanoCategory.MUST_BE);
      assertThat(result.getEvaluatedBy()).isEqualTo(SECOND_EVALUATOR);
      assertThat(result.getEvaluatedAt()).isEqualTo(SECOND_AT);
      assertThat(result.getUpdatedAt()).isEqualTo(SECOND_AT);
      assertThat(result.getCreatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("同じKanoカテゴリで分類し直したときも、評価者と評価日時を記録し直す（D8）")
    void shouldRecordEvaluatorEvenWhenCategoryUnchanged() {
      KanoClassificationResult result = classified(KanoCategory.ATTRACTIVE);

      result.reclassify(KanoCategory.ATTRACTIVE, SECOND_EVALUATOR, SECOND_AT);

      assertThat(result.getKanoCategory()).isEqualTo(KanoCategory.ATTRACTIVE);
      assertThat(result.getEvaluatedBy()).isEqualTo(SECOND_EVALUATOR);
      assertThat(result.getEvaluatedAt()).isEqualTo(SECOND_AT);
      assertThat(result.getUpdatedAt()).isEqualTo(SECOND_AT);
    }

    @Test
    @DisplayName("分類し直しの評価日時がナノ秒を含むとき、評価日時・更新日時はマイクロ秒に切り捨てた値になり、作成日時は元のまま（D10）")
    void shouldTruncateEvaluatedAtToMicros() {
      KanoClassificationResult result = classified(KanoCategory.ATTRACTIVE);

      result.reclassify(KanoCategory.REVERSE, SECOND_EVALUATOR, SECOND_AT_WITH_NANOS);

      LocalDateTime expected = SECOND_AT_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
      assertThat(expected.getNano()).isEqualTo(987_654_000);
      assertThat(result.getEvaluatedAt()).isEqualTo(expected);
      assertThat(result.getUpdatedAt()).isEqualTo(expected);
      assertThat(result.getCreatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("Kanoカテゴリ・評価者・評価日時がnullのとき、NullPointerExceptionとなる（INF-PR-03 必須属性、代替フロー3a）")
    void shouldRejectNullArguments() {
      KanoClassificationResult result = classified(KanoCategory.ATTRACTIVE);

      assertThatThrownBy(() -> result.reclassify(null, SECOND_EVALUATOR, SECOND_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> result.reclassify(KanoCategory.MUST_BE, null, SECOND_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> result.reclassify(KanoCategory.MUST_BE, SECOND_EVALUATOR, null))
          .isInstanceOf(NullPointerException.class);
    }
  }
}
