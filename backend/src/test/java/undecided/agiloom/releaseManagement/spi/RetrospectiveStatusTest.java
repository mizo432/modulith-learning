package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * レトロスペクティブの状態（INF-AD-08 状態）の単体テスト（UC-AD-017）。
 *
 * <p>INF-AD-08 の状態遷移表は記録済（遷移元「-」、トリガー UC-AD-017）→ 完了の 2 値で、初期状態は記録済とする
 * （docs/plans/issue-790-plan.md R3）。日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
@Tag("small")
@DisplayName("レトロスペクティブの状態（INF-AD-08 状態）の単体テスト（UC-AD-017）")
class RetrospectiveStatusTest {

  @Test
  @DisplayName("状態のコード値は INF-AD-08 の2値（記録済・完了）である（R3）")
  void shouldDefineCodesOfInfAd08() {
    assertThat(RetrospectiveStatus.values())
        .extracting(Enum::name)
        .containsExactly("RECORDED", "COMPLETED");
  }

  @Test
  @DisplayName("各状態の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(RetrospectiveStatus.RECORDED.label()).isEqualTo("記録済");
    assertThat(RetrospectiveStatus.COMPLETED.label()).isEqualTo("完了");
  }
}
