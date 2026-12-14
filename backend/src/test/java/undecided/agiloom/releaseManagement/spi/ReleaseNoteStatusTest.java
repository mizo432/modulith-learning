package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("リリースノートの状態（INF-AD-02 状態）の単体テスト（UC-AD-004）")
class ReleaseNoteStatusTest {

  @Test
  @DisplayName("状態のコード値は INF-AD-02 の2値（ドラフト・公開）である")
  void shouldDefineCodesOfInfAd02() {
    assertThat(ReleaseNoteStatus.values())
        .extracting(Enum::name)
        .containsExactly("DRAFT", "PUBLISHED");
  }

  @Test
  @DisplayName("各状態の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(ReleaseNoteStatus.DRAFT.label()).isEqualTo("ドラフト");
    assertThat(ReleaseNoteStatus.PUBLISHED.label()).isEqualTo("公開");
  }
}
