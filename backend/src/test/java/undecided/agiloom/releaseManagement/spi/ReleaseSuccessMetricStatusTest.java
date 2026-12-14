package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 成功指標の状態（INF-AD-05 状態）の単体テスト（UC-AD-010）。
 *
 * <p>DB にはコード値だけを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。英語コードは設計判断（docs/plans/issue-783-plan.md
 * R9）。UC-AD-010 が作るのは初期状態（定義済）だけで、遷移は UC-AD-011 の範囲。
 */
@Tag("small")
@DisplayName("成功指標の状態の単体テスト（UC-AD-010、INF-AD-05）")
class ReleaseSuccessMetricStatusTest {

  @Test
  @DisplayName("コード値は定義済・測定中・達成・未達成の4つで、英語コードで持つ（INF-AD-05 状態、ADR-003）")
  void shouldDefineFourCodes() {
    assertThat(ReleaseSuccessMetricStatus.values())
        .extracting(Enum::name)
        .containsExactly("DEFINED", "MEASURING", "ACHIEVED", "NOT_ACHIEVED");
  }

  @Test
  @DisplayName("日本語ラベルは項目辞書の状態名と一致する")
  void shouldMapLabels() {
    assertThat(ReleaseSuccessMetricStatus.DEFINED.label()).isEqualTo("定義済");
    assertThat(ReleaseSuccessMetricStatus.MEASURING.label()).isEqualTo("測定中");
    assertThat(ReleaseSuccessMetricStatus.ACHIEVED.label()).isEqualTo("達成");
    assertThat(ReleaseSuccessMetricStatus.NOT_ACHIEVED.label()).isEqualTo("未達成");
  }

  @Test
  @DisplayName("コード値はDBの状態列の最大文字数に収まる")
  void codesShouldFitStatusColumn() {
    assertThat(ReleaseSuccessMetricStatus.values())
        .allSatisfy(
            status ->
                assertThat(status.name().length())
                    .isLessThanOrEqualTo(ReleaseSuccessMetric.STATUS_MAX_LENGTH));
  }
}
