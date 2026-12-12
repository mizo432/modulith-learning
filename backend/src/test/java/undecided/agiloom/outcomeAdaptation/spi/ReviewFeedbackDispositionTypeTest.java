package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("small")
@DisplayName("フィードバックの対応方針の種類（UC-SR-009 基本フロー6、INF-SR-13）の単体テスト")
class ReviewFeedbackDispositionTypeTest {

  @Test
  @DisplayName("対応方針はINF-SR-13の列挙値の6種類だけをコード値で表す（EVT-SR-009・SR-04の「対応/延期/見送り」は正本でないため持たない、ADR-003）")
  void shouldDefineSixDispositionCodes() {
    assertThat(ReviewFeedbackDispositionType.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder(
            "ADD_BACKLOG", "MODIFY_STORY", "INVESTIGATE", "HOLD", "NO_ACTION", "NEED_INFO");
  }

  @Test
  @DisplayName("対応方針の日本語ラベルはINF-SR-13の名称をアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(ReviewFeedbackDispositionType.ADD_BACKLOG.label()).isEqualTo("バックログに追加");
    assertThat(ReviewFeedbackDispositionType.MODIFY_STORY.label()).isEqualTo("既存Storyを変更");
    assertThat(ReviewFeedbackDispositionType.INVESTIGATE.label()).isEqualTo("調査する");
    assertThat(ReviewFeedbackDispositionType.HOLD.label()).isEqualTo("保留");
    assertThat(ReviewFeedbackDispositionType.NO_ACTION.label()).isEqualTo("対応しない");
    assertThat(ReviewFeedbackDispositionType.NEED_INFO.label()).isEqualTo("追加情報を確認");
  }

  @ParameterizedTest(name = "{0} のコード値は対応方針列の最大文字数に収まる")
  @EnumSource(ReviewFeedbackDispositionType.class)
  @DisplayName("すべての対応方針のコード値が対応方針列の最大文字数に収まる（ADR-002）")
  void allDispositionCodesFitInColumn(ReviewFeedbackDispositionType type) {
    assertThat(type.name().length())
        .isLessThanOrEqualTo(ReviewFeedbackDisposition.DISPOSITION_MAX_LENGTH);
  }
}
