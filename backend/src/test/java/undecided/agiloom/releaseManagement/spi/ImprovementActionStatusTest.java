package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 改善アクションの状態（INF-AD-09 状態）の単体テスト（UC-AD-019）。
 *
 * <p>INF-AD-09 の状態遷移は未着手（遷移元「-」、トリガー UC-AD-019）→ 実行中 → 完了 → 効果確認中の 4 値で、DB には英語のコード値
 * だけを持ち、日本語ラベルはアプリ側で対応付ける（docs/plans/issue-792-plan.md R8、ADR-003）。
 */
@Tag("small")
@DisplayName("改善アクションの状態（INF-AD-09 状態）の単体テスト（UC-AD-019）")
class ImprovementActionStatusTest {

  @Test
  @DisplayName("状態のコード値は INF-AD-09 の4値（未着手・実行中・完了・効果確認中）である（R8）")
  void shouldDefineCodesOfInfAd09() {
    assertThat(ImprovementActionStatus.values())
        .extracting(Enum::name)
        .containsExactly("NOT_STARTED", "IN_PROGRESS", "COMPLETED", "EFFECT_VERIFYING");
  }

  @Test
  @DisplayName("各状態の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(ImprovementActionStatus.NOT_STARTED.label()).isEqualTo("未着手");
    assertThat(ImprovementActionStatus.IN_PROGRESS.label()).isEqualTo("実行中");
    assertThat(ImprovementActionStatus.COMPLETED.label()).isEqualTo("完了");
    assertThat(ImprovementActionStatus.EFFECT_VERIFYING.label()).isEqualTo("効果確認中");
  }
}
