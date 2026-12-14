package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * フィードバックの状態（INF-AD-07 状態）の単体テスト（UC-AD-015）。
 *
 * <p>INF-AD-07 の状態遷移表は新規（遷移元「-」）→ 対応中 → 完了／保留の 4 値で、初期状態は新規とする（項目辞書が初期状態の正本。
 * spec の fallback の COLLECTED は採らない、docs/plans/issue-788-plan.md F4）。日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
@Tag("small")
@DisplayName("フィードバックの状態（INF-AD-07 状態）の単体テスト（UC-AD-015）")
class FeedbackStatusTest {

  @Test
  @DisplayName("状態のコード値は INF-AD-07 の4値（新規・対応中・完了・保留）であり、COLLECTED を持たない（F4）")
  void shouldDefineCodesOfInfAd07() {
    assertThat(FeedbackStatus.values())
        .extracting(Enum::name)
        .containsExactly("NEW", "IN_PROGRESS", "COMPLETED", "ON_HOLD");
  }

  @Test
  @DisplayName("各状態の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(FeedbackStatus.NEW.label()).isEqualTo("新規");
    assertThat(FeedbackStatus.IN_PROGRESS.label()).isEqualTo("対応中");
    assertThat(FeedbackStatus.COMPLETED.label()).isEqualTo("完了");
    assertThat(FeedbackStatus.ON_HOLD.label()).isEqualTo("保留");
  }
}
