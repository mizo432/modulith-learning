package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("small")
@DisplayName("フィードバックの分類（UC-SR-008 制約1、INF-SR-12）の単体テスト")
class ReviewFeedbackCategoryTest {

  @Test
  @DisplayName("分類はINF-SR-12の列挙値の7種類だけを区分のコード値で表す（制約1、ADR-003）")
  void shouldDefineSevenCategoryCodes() {
    assertThat(ReviewFeedbackCategory.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder(
            "NEW_FEATURE",
            "IMPROVE_FEATURE",
            "BUG",
            "RULE_CHANGE",
            "UI_UX",
            "QUESTION",
            "OTHER");
  }

  @Test
  @DisplayName("分類の日本語ラベルはアプリ側で対応付ける（制約1の名称、ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(ReviewFeedbackCategory.NEW_FEATURE.label()).isEqualTo("新機能要望");
    assertThat(ReviewFeedbackCategory.IMPROVE_FEATURE.label()).isEqualTo("既存機能改善");
    assertThat(ReviewFeedbackCategory.BUG.label()).isEqualTo("不具合");
    assertThat(ReviewFeedbackCategory.RULE_CHANGE.label()).isEqualTo("業務ルール変更");
    assertThat(ReviewFeedbackCategory.UI_UX.label()).isEqualTo("UI/UX改善");
    assertThat(ReviewFeedbackCategory.QUESTION.label()).isEqualTo("質問・確認");
    assertThat(ReviewFeedbackCategory.OTHER.label()).isEqualTo("その他");
  }

  @ParameterizedTest(name = "{0} のコード値は分類列の最大文字数に収まる")
  @EnumSource(ReviewFeedbackCategory.class)
  @DisplayName("すべての分類のコード値が分類列の最大文字数に収まる（ADR-002）")
  void allCategoryCodesFitInColumn(ReviewFeedbackCategory category) {
    assertThat(category.name().length()).isLessThanOrEqualTo(ReviewFeedback.CATEGORY_MAX_LENGTH);
  }
}
