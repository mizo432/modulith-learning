package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("Sprint Review状態（INF-SR-11）の単体テスト")
class SprintReviewStatusTest {

  @Test
  @DisplayName("状態のコード値は INF-SR-11 の5値である")
  void shouldDefineCodesOfInfSr11() {
    assertThat(SprintReviewStatus.values())
        .extracting(Enum::name)
        .containsExactly("NOT_PREPARED", "PREPARING", "PREPARED", "IN_PROGRESS", "COMPLETED");
  }

  @Test
  @DisplayName("各状態の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(SprintReviewStatus.NOT_PREPARED.label()).isEqualTo("未準備");
    assertThat(SprintReviewStatus.PREPARING.label()).isEqualTo("準備中");
    assertThat(SprintReviewStatus.PREPARED.label()).isEqualTo("準備完了");
    assertThat(SprintReviewStatus.IN_PROGRESS.label()).isEqualTo("開催中");
    assertThat(SprintReviewStatus.COMPLETED.label()).isEqualTo("完了");
  }
}
