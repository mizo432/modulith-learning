package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("small")
@DisplayName("TaskStatusの状態遷移ルールのテスト（UC-SP-008、COND-SP-04）")
class TaskStatusTest {

  @ParameterizedTest(name = "{0} → {1} は {2}")
  @CsvSource({
    "TODO, TODO, false",
    "TODO, IN_PROGRESS, true",
    "TODO, IN_REVIEW, false",
    "TODO, DONE, false",
    "IN_PROGRESS, TODO, false",
    "IN_PROGRESS, IN_PROGRESS, false",
    "IN_PROGRESS, IN_REVIEW, true",
    "IN_PROGRESS, DONE, true",
    "IN_REVIEW, TODO, false",
    "IN_REVIEW, IN_PROGRESS, true",
    "IN_REVIEW, IN_REVIEW, false",
    "IN_REVIEW, DONE, true",
    "DONE, TODO, false",
    "DONE, IN_PROGRESS, false",
    "DONE, IN_REVIEW, false",
    "DONE, DONE, false"
  })
  @DisplayName("定義された状態遷移のみ許可する")
  void shouldAllowOnlyDefinedTransitions(TaskStatus from, TaskStatus to, boolean expected) {
    assertThat(from.canTransitionTo(to)).isEqualTo(expected);
  }
}
