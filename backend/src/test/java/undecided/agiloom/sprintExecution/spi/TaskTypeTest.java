package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("small")
@DisplayName("TaskTypeのテスト（INF-SP-12 タスク種類）")
class TaskTypeTest {

  @Test
  @DisplayName("タスク種類はINF-SP-12の対照表の5種類である")
  void shouldHaveFiveTypes() {
    assertThat(TaskType.values())
        .containsExactly(
            TaskType.STORY,
            TaskType.URGENT,
            TaskType.TECH_DEBT,
            TaskType.MAINTENANCE,
            TaskType.INVESTIGATION);
  }

  @Test
  @DisplayName("各タスク種類はINF-SP-12のtask_type_nameを表示ラベルとして持つ（ADR-003）")
  void shouldHaveLabels() {
    assertThat(TaskType.STORY.label()).isEqualTo("Story実現のための開発Task");
    assertThat(TaskType.URGENT.label()).isEqualTo("Urgent Task");
    assertThat(TaskType.TECH_DEBT.label()).isEqualTo("技術的負債の解消");
    assertThat(TaskType.MAINTENANCE.label()).isEqualTo("保守・運用Task");
    assertThat(TaskType.INVESTIGATION.label()).isEqualTo("調査Task");
  }

  @Test
  @DisplayName("コード値の長さは種類コードの最大文字数以内である")
  void shouldFitTaskTypeMaxLength() {
    for (TaskType type : TaskType.values()) {
      assertThat(type.name()).hasSizeLessThanOrEqualTo(Task.TASK_TYPE_MAX_LENGTH);
    }
  }
}
