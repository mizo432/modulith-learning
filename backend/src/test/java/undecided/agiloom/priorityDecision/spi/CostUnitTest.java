package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * コストの単位の単体テスト（UC-PR-007 コストを見積もる）。
 *
 * <p>コストは人日またはストーリーポイントで入力する（UC-PR-007 制約1）。区分値のため、enum で持ち DB にはコード値だけを保存する
 * （ADR-003、docs/plans/issue-1022-plan.md M5）。
 */
@Tag("small")
@DisplayName("コストの単位の単体テスト（UC-PR-007 制約1）")
class CostUnitTest {

  @Test
  @DisplayName("コード値は人日・ストーリーポイントの2つで、英語コードPERSON_DAY・STORY_POINTで持つ（UC-PR-007 制約1、ADR-003、M5）")
  void shouldDefineTwoCodes() {
    assertThat(CostUnit.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder("PERSON_DAY", "STORY_POINT");
  }

  @Test
  @DisplayName("日本語ラベルは人日・ストーリーポイントと対応する")
  void shouldMapLabels() {
    assertThat(CostUnit.PERSON_DAY.label()).isEqualTo("人日");
    assertThat(CostUnit.STORY_POINT.label()).isEqualTo("ストーリーポイント");
  }

  @Test
  @DisplayName("コード値はDBのコストの単位の列の最大文字数（COST_UNIT_MAX_LENGTH）に収まる（ADR-002）")
  void codesShouldFitCostUnitColumn() {
    assertThat(CostUnit.values())
        .allSatisfy(
            unit ->
                assertThat(unit.name().length())
                    .isLessThanOrEqualTo(CostEstimate.COST_UNIT_MAX_LENGTH));
  }
}
