package undecided.agiloom.productDiscovery.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("ExperimentPlanStatusのテスト")
class ExperimentPlanStatusTest {

  @Test
  @DisplayName("完了は終端状態で、下書き・実施中は終端状態ではない")
  void shouldTreatCompletedAsTerminal() {
    assertThat(ExperimentPlanStatus.COMPLETED.isTerminal()).isTrue();
    assertThat(ExperimentPlanStatus.DRAFT.isTerminal()).isFalse();
    assertThat(ExperimentPlanStatus.IN_PROGRESS.isTerminal()).isFalse();
  }
}
