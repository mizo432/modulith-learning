package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 仮説検証の状態（INF-AD-06 状態）の単体テスト（UC-AD-013）。
 *
 * <p>INF-AD-06 の状態遷移表は検証中（遷移元「-」）→ 検証完了（遷移先「-」）の 2 値で、検証完了は終端状態とする
 * （docs/plans/issue-786-plan.md H4）。日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
@Tag("small")
@DisplayName("仮説検証の状態（INF-AD-06 状態）の単体テスト（UC-AD-013）")
class HypothesisVerificationStatusTest {

  @Test
  @DisplayName("状態のコード値は INF-AD-06 の2値（検証中・検証完了）である")
  void shouldDefineCodesOfInfAd06() {
    assertThat(HypothesisVerificationStatus.values())
        .extracting(Enum::name)
        .containsExactly("IN_PROGRESS", "COMPLETED");
  }

  @Test
  @DisplayName("各状態の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(HypothesisVerificationStatus.IN_PROGRESS.label()).isEqualTo("検証中");
    assertThat(HypothesisVerificationStatus.COMPLETED.label()).isEqualTo("検証完了");
  }
}
