package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("Review議題の区分（UC-SR-004 制約1）の単体テスト")
class ReviewAgendaTypeTest {

  @Test
  @DisplayName("必須議題（Sprint Goalの確認・成果デモ）を区分のコード値で表す（ADR-003 区分値で判定する）")
  void shouldDefineRequiredAgendaTypes() {
    assertThat(ReviewAgendaType.values())
        .extracting(Enum::name)
        .contains("SPRINT_GOAL_CHECK", "INCREMENT_DEMO", "OTHER");
  }

  @Test
  @DisplayName("すべての区分コード値が区分列の最大文字数に収まる（ADR-002）")
  void allAgendaTypeCodesFitInColumn() {
    for (ReviewAgendaType type : ReviewAgendaType.values()) {
      assertThat(type.name().length()).isLessThanOrEqualTo(ReviewAgenda.AGENDA_TYPE_MAX_LENGTH);
    }
  }

  @Test
  @DisplayName("区分の日本語ラベルはアプリ側で対応付ける（ADR-003）")
  void shouldMapJapaneseLabels() {
    assertThat(ReviewAgendaType.SPRINT_GOAL_CHECK.label()).isEqualTo("Sprint Goalの確認");
    assertThat(ReviewAgendaType.INCREMENT_DEMO.label()).isEqualTo("成果デモ");
  }
}
