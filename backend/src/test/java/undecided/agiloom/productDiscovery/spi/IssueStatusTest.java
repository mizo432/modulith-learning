package undecided.agiloom.productDiscovery.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("small")
@DisplayName("IssueStatusのテスト")
class IssueStatusTest {

  @ParameterizedTest(name = "{0} → {1} は {2}")
  @CsvSource({
    "NEW, NEW, true",
    "NEW, INVESTIGATING, true",
    "NEW, RESOLVED, false",
    "NEW, ON_HOLD, false",
    "INVESTIGATING, NEW, false",
    "INVESTIGATING, INVESTIGATING, true",
    "INVESTIGATING, RESOLVED, true",
    "INVESTIGATING, ON_HOLD, true",
    "RESOLVED, NEW, false",
    "RESOLVED, INVESTIGATING, false",
    "RESOLVED, RESOLVED, false",
    "RESOLVED, ON_HOLD, false",
    "ON_HOLD, NEW, false",
    "ON_HOLD, INVESTIGATING, false",
    "ON_HOLD, RESOLVED, false",
    "ON_HOLD, ON_HOLD, false"
  })
  @DisplayName("状態遷移図（ステートマシン図_課題）に沿った遷移だけを許す")
  void shouldAllowOnlyTransitionsInStateMachine(
      IssueStatus from, IssueStatus to, boolean expected) {
    assertThat(from.canTransitionTo(to)).isEqualTo(expected);
  }

  @ParameterizedTest(name = "{0} の終端判定は {1}")
  @CsvSource({"NEW, false", "INVESTIGATING, false", "RESOLVED, true", "ON_HOLD, true"})
  @DisplayName("解決・保留は終端状態である")
  void shouldTreatResolvedAndOnHoldAsTerminal(IssueStatus status, boolean expected) {
    assertThat(status.isTerminal()).isEqualTo(expected);
  }
}
