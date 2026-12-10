package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("NotificationTypeのテスト（UC-SP-013 制約2）")
class NotificationTypeTest {

  @Test
  @DisplayName("通知種類はメンション・担当変更・期限・判断待ちの4種類である")
  void shouldHaveFourTypes() {
    assertThat(NotificationType.values())
        .containsExactly(
            NotificationType.MENTION,
            NotificationType.ASSIGNEE_CHANGE,
            NotificationType.DUE_DATE,
            NotificationType.AWAITING_DECISION);
  }

  @Test
  @DisplayName("各通知種類は日本語の表示ラベルを持つ（ADR-003）")
  void shouldHaveJapaneseLabels() {
    assertThat(NotificationType.MENTION.label()).isEqualTo("メンション");
    assertThat(NotificationType.ASSIGNEE_CHANGE.label()).isEqualTo("担当変更");
    assertThat(NotificationType.DUE_DATE.label()).isEqualTo("期限");
    assertThat(NotificationType.AWAITING_DECISION.label()).isEqualTo("判断待ち");
  }

  @Test
  @DisplayName("コード値の長さは種別コードの最大文字数以内である")
  void shouldFitTypeMaxLength() {
    for (NotificationType type : NotificationType.values()) {
      assertThat(type.name()).hasSizeLessThanOrEqualTo(Notification.TYPE_MAX_LENGTH);
    }
  }
}
