package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 評価カテゴリ（VAR-PR-02）の単体テスト（UC-PR-001）。
 *
 * <p>必須評価項目の判定（UC-PR-001 制約1）の分岐に使う区分値のため、enum で持ち DB にはコード値だけを保存する（ADR-003）。
 */
@Tag("small")
@DisplayName("評価カテゴリの単体テスト（UC-PR-001、VAR-PR-02）")
class EvaluationCategoryTest {

  @Test
  @DisplayName("コード値は価値・Kano・リスク・コストの4つで、英語コードで持つ（VAR-PR-02、ADR-003）")
  void shouldDefineFourCodes() {
    assertThat(EvaluationCategory.values())
        .extracting(Enum::name)
        .containsExactly("VALUE", "KANO", "RISK", "COST");
  }

  @Test
  @DisplayName("日本語ラベルはVAR-PR-02の値と一致する")
  void shouldMapLabels() {
    assertThat(EvaluationCategory.VALUE.label()).isEqualTo("価値");
    assertThat(EvaluationCategory.KANO.label()).isEqualTo("Kano");
    assertThat(EvaluationCategory.RISK.label()).isEqualTo("リスク");
    assertThat(EvaluationCategory.COST.label()).isEqualTo("コスト");
  }

  @Test
  @DisplayName("コード値はDBのカテゴリ列の最大文字数に収まる（ADR-002）")
  void codesShouldFitCategoryColumn() {
    assertThat(EvaluationCategory.values())
        .allSatisfy(
            category ->
                assertThat(category.name().length())
                    .isLessThanOrEqualTo(EvaluationCriteria.CATEGORY_MAX_LENGTH));
  }
}
