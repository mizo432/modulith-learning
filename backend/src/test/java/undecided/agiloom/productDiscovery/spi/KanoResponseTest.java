package undecided.agiloom.productDiscovery.spi;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("KanoResponseのテスト")
class KanoResponseTest {

  @Test
  @DisplayName("機能的質問への回答が未入力のとき、IllegalArgumentExceptionとなる")
  void shouldRejectNullFunctionalAnswer() {
    assertThatThrownBy(() -> new KanoResponse(null, KanoAnswer.DISLIKE))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("非機能的質問への回答が未入力のとき、IllegalArgumentExceptionとなる")
  void shouldRejectNullNonFunctionalAnswer() {
    assertThatThrownBy(() -> new KanoResponse(KanoAnswer.LIKE, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
