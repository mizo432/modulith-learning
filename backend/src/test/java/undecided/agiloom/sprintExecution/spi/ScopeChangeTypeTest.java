package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("ScopeChangeTypeのテスト（UC-SP-024 Sprint Scope Changeの変更種別）")
class ScopeChangeTypeTest {

  @Test
  @DisplayName("変更種別はUrgentタスクの追加と削除の2種類である（UC-SP-024、BUC-SP-06 制約3）")
  void shouldHaveAddAndRemove() {
    assertThat(ScopeChangeType.values())
        .containsExactly(ScopeChangeType.ADD, ScopeChangeType.REMOVE);
  }

  @Test
  @DisplayName("各変更種別は日本語の表示ラベルを持つ（ADR-003）")
  void shouldHaveLabels() {
    assertThat(ScopeChangeType.ADD.label()).isEqualTo("追加");
    assertThat(ScopeChangeType.REMOVE.label()).isEqualTo("削除");
  }

  @Test
  @DisplayName("コード値の長さは変更種別コードの最大文字数以内である（ADR-002）")
  void shouldFitChangeTypeMaxLength() {
    for (ScopeChangeType type : ScopeChangeType.values()) {
      assertThat(type.name())
          .hasSizeLessThanOrEqualTo(SprintScopeChange.CHANGE_TYPE_MAX_LENGTH);
    }
  }
}
