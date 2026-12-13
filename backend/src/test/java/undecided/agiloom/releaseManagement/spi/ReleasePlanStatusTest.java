package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("リリース計画の状態（INF-AD-01 状態）の単体テスト")
class ReleasePlanStatusTest {

  @Test
  @DisplayName("状態のコード値は INF-AD-01 の5値（計画中・準備中・準備完了・実施中・完了）である（計画D1）")
  void shouldDefineCodesOfInfAd01() {
    assertThat(ReleasePlanStatus.values())
        .extracting(Enum::name)
        .containsExactly("PLANNED", "PREPARING", "PREPARED", "IN_PROGRESS", "COMPLETED");
  }

  @Test
  @DisplayName("各状態の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(ReleasePlanStatus.PLANNED.label()).isEqualTo("計画中");
    assertThat(ReleasePlanStatus.PREPARING.label()).isEqualTo("準備中");
    assertThat(ReleasePlanStatus.PREPARED.label()).isEqualTo("準備完了");
    assertThat(ReleasePlanStatus.IN_PROGRESS.label()).isEqualTo("実施中");
    assertThat(ReleasePlanStatus.COMPLETED.label()).isEqualTo("完了");
  }
}
