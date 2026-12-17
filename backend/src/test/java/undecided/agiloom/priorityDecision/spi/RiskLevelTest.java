package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * リスクレベル（INF-PR-11）の単体テスト（UC-PR-006 リスクを評価する）。
 *
 * <p>リスクレベルは高・中・低から選ぶ（UC-PR-006 制約1）。区分値のため、enum で持ち DB にはコード値だけを保存する（ADR-003、
 * docs/plans/issue-1021-plan.md M4・M5）。
 */
@Tag("small")
@DisplayName("リスクレベルの単体テスト（UC-PR-006、INF-PR-11）")
class RiskLevelTest {

  @Test
  @DisplayName("コード値は高・中・低の3つで、英語コードHIGH・MEDIUM・LOWで持つ（UC-PR-006 制約1、ADR-003、M4）")
  void shouldDefineThreeCodes() {
    assertThat(RiskLevel.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder("HIGH", "MEDIUM", "LOW");
  }

  @Test
  @DisplayName("日本語ラベルは高・中・低と対応する（INF-PR-11）")
  void shouldMapLabels() {
    assertThat(RiskLevel.HIGH.label()).isEqualTo("高");
    assertThat(RiskLevel.MEDIUM.label()).isEqualTo("中");
    assertThat(RiskLevel.LOW.label()).isEqualTo("低");
  }

  @Test
  @DisplayName("コード値はDBのリスクレベル列の最大文字数（RISK_LEVEL_MAX_LENGTH）に収まる（ADR-002）")
  void codesShouldFitRiskLevelColumn() {
    assertThat(RiskLevel.values())
        .allSatisfy(
            level ->
                assertThat(level.name().length())
                    .isLessThanOrEqualTo(RiskAssessment.RISK_LEVEL_MAX_LENGTH));
  }
}
