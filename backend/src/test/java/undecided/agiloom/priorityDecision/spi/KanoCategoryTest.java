package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Kano カテゴリ（INF-PR-10）の単体テスト（UC-PR-005 Kano分類を行う）。
 *
 * <p>カテゴリは 5 つから選ぶ（UC-PR-005 制約1）。優先順位の計算の分岐に使う区分値のため、enum で持ち DB にはコード値だけを保存する
 * （ADR-003、docs/plans/issue-1020-plan.md M4・M5）。コード値は項目辞書 2.8 の Kano 分類のコード値に合わせる。
 */
@Tag("small")
@DisplayName("Kanoカテゴリの単体テスト（UC-PR-005、INF-PR-10）")
class KanoCategoryTest {

  @Test
  @DisplayName("コード値は当たり前品質・一元品質・魅力的品質・無関心品質・逆品質の5つで、英語コードで持つ（UC-PR-005 制約1、ADR-003）")
  void shouldDefineFiveCodes() {
    assertThat(KanoCategory.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder(
            "MUST_BE", "ONE_DIMENSIONAL", "ATTRACTIVE", "INDIFFERENT", "REVERSE");
  }

  @Test
  @DisplayName("日本語ラベルはKanoモデルの5つの品質の名前と対応する（INF-PR-10 名前）")
  void shouldMapLabels() {
    assertThat(KanoCategory.MUST_BE.label()).isEqualTo("当たり前品質");
    assertThat(KanoCategory.ONE_DIMENSIONAL.label()).isEqualTo("一元品質");
    assertThat(KanoCategory.ATTRACTIVE.label()).isEqualTo("魅力的品質");
    assertThat(KanoCategory.INDIFFERENT.label()).isEqualTo("無関心品質");
    assertThat(KanoCategory.REVERSE.label()).isEqualTo("逆品質");
  }

  @Test
  @DisplayName("コード値はDBのKanoカテゴリ列の最大文字数（KANO_CATEGORY_MAX_LENGTH）に収まる（ADR-002）")
  void codesShouldFitKanoCategoryColumn() {
    assertThat(KanoCategory.values())
        .allSatisfy(
            category ->
                assertThat(category.name().length())
                    .isLessThanOrEqualTo(KanoClassificationResult.KANO_CATEGORY_MAX_LENGTH));
  }
}
