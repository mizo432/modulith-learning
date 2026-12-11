package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("デモの成否の区分（UC-SR-006 基本フロー5・代替フロー4a）の単体テスト")
class DemoOutcomeTest {

  @Test
  @DisplayName("成否を区分のコード値（SUCCEEDED・FAILED）で表す（ADR-003 区分値で判定する）")
  void shouldDefineOutcomeCodes() {
    assertThat(DemoOutcome.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder("SUCCEEDED", "FAILED");
  }

  @Test
  @DisplayName("すべての区分コード値が区分列の最大文字数に収まる（ADR-002）")
  void allOutcomeCodesFitInColumn() {
    for (DemoOutcome outcome : DemoOutcome.values()) {
      assertThat(outcome.name().length())
          .isLessThanOrEqualTo(SprintReviewDemoTarget.DEMO_OUTCOME_MAX_LENGTH);
    }
  }

  @Test
  @DisplayName("区分列の最大文字数は20（物理モデルの enum 規約 VARCHAR(20)）")
  void demoOutcomeMaxLengthIs20() {
    assertThat(SprintReviewDemoTarget.DEMO_OUTCOME_MAX_LENGTH).isEqualTo(20);
  }

  @Test
  @DisplayName("区分の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(DemoOutcome.SUCCEEDED.label()).isEqualTo("成功");
    assertThat(DemoOutcome.FAILED.label()).isEqualTo("失敗");
  }
}
