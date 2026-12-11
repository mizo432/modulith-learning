package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Taskのテスト（INF-SP-10、UC-SP-020）")
class TaskTest {

  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);

  @Test
  @DisplayName("Urgentタスクを登録すると、種類URGENT・状態TODO（未着手）・作成日時と更新日時が同じ時刻になる")
  void shouldRegisterUrgentTask() {
    Task task = Task.registerUrgent(TASK_ID, SPRINT_ID, "本番障害の対応", "決済APIが500を返す", NOW);

    assertThat(task.getId()).isEqualTo(TASK_ID);
    assertThat(task.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(task.getTitle()).isEqualTo("本番障害の対応");
    assertThat(task.getDescription()).isEqualTo("決済APIが500を返す");
    assertThat(task.getTaskType()).isEqualTo(TaskType.URGENT);
    assertThat(task.getStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(task.getCreatedAt()).isEqualTo(NOW);
    assertThat(task.getUpdatedAt()).isEqualTo(NOW);
    assertThat(task.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("説明を省略したとき、説明なしで登録できる")
  void shouldRegisterUrgentTaskWithoutDescription() {
    Task task = Task.registerUrgent(TASK_ID, SPRINT_ID, "本番障害の対応", null, NOW);

    assertThat(task.getDescription()).isNull();
    assertThat(task.getTaskType()).isEqualTo(TaskType.URGENT);
  }

  @Test
  @DisplayName("項目の最大文字数は、タイトル200・説明2000・種類と状態のコード20である")
  void shouldDefineMaxLengths() {
    assertThat(Task.TITLE_MAX_LENGTH).isEqualTo(200);
    assertThat(Task.DESCRIPTION_MAX_LENGTH).isEqualTo(2000);
    assertThat(Task.TASK_TYPE_MAX_LENGTH).isEqualTo(20);
    assertThat(Task.STATUS_MAX_LENGTH).isEqualTo(20);
  }

  @Test
  @DisplayName("状態のコード値の長さは状態コードの最大文字数以内である")
  void shouldFitStatusMaxLength() {
    for (TaskStatus status : TaskStatus.values()) {
      assertThat(status.name()).hasSizeLessThanOrEqualTo(Task.STATUS_MAX_LENGTH);
    }
  }
}
