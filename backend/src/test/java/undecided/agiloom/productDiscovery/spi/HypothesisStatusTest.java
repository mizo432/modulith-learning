package undecided.agiloom.productDiscovery.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("small")
@DisplayName("HypothesisStatusのテスト")
class HypothesisStatusTest {

  @ParameterizedTest(name = "{0} → {1} は {2}")
  @CsvSource({
    "UNVERIFIED, UNVERIFIED, true",
    "UNVERIFIED, VERIFYING,  true",
    "UNVERIFIED, SUPPORTED,  false",
    "UNVERIFIED, REFUTED,    false",
    "VERIFYING,  UNVERIFIED, false",
    "VERIFYING,  VERIFYING,  true",
    "VERIFYING,  SUPPORTED,  true",
    "VERIFYING,  REFUTED,    true",
    "SUPPORTED,  UNVERIFIED, false",
    "SUPPORTED,  VERIFYING,  false",
    "SUPPORTED,  SUPPORTED,  false",
    "SUPPORTED,  REFUTED,    false",
    "REFUTED,    UNVERIFIED, false",
    "REFUTED,    VERIFYING,  false",
    "REFUTED,    SUPPORTED,  false",
    "REFUTED,    REFUTED,    false"
  })
  @DisplayName("ステートマシン図_仮説に従って遷移の可否を返す")
  void shouldFollowStateMachine(HypothesisStatus from, HypothesisStatus to, boolean expected) {
    assertThat(from.canTransitionTo(to)).isEqualTo(expected);
  }

  @Test
  @DisplayName("支持・反証は終端状態で、未検証・検証中は終端状態ではない")
  void shouldTreatSupportedAndRefutedAsTerminal() {
    assertThat(HypothesisStatus.SUPPORTED.isTerminal()).isTrue();
    assertThat(HypothesisStatus.REFUTED.isTerminal()).isTrue();
    assertThat(HypothesisStatus.UNVERIFIED.isTerminal()).isFalse();
    assertThat(HypothesisStatus.VERIFYING.isTerminal()).isFalse();
  }
}
