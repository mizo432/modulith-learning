package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * 成功指標の状態の終端判定の単体テスト（UC-AD-011）。
 *
 * <p>INF-AD-05 の状態遷移表で遷移先がない（「-」）のは達成だけで、未達成は測定中へ戻れるため終端状態ではない
 * （docs/plans/issue-784-plan.md U2）。判定は enum 定数で行い、ラベルの文字列で比べない（ADR-003）。
 */
@Tag("small")
@DisplayName("成功指標の状態の終端判定の単体テスト（UC-AD-011、INF-AD-05）")
class ReleaseSuccessMetricStatusTerminalTest {

  @Test
  @DisplayName("達成は終端状態である（状態遷移表で遷移先が「-」）")
  void achievedShouldBeTerminal() {
    assertThat(ReleaseSuccessMetricStatus.ACHIEVED.isTerminal()).isTrue();
  }

  @ParameterizedTest
  @EnumSource(
      value = ReleaseSuccessMetricStatus.class,
      names = {"DEFINED", "MEASURING", "NOT_ACHIEVED"})
  @DisplayName("定義済・測定中・未達成は終端状態ではない（未達成は測定中へ遷移できる）")
  void othersShouldNotBeTerminal(ReleaseSuccessMetricStatus status) {
    assertThat(status.isTerminal()).isFalse();
  }
}
