package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Taskのテスト（INF-SP-10、UC-SP-020・UC-SP-021）")
class TaskTest {

  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final LocalDateTime LATER = LocalDateTime.of(2026, 12, 12, 15, 30);
  private static final LocalDateTime LATEST = LocalDateTime.of(2026, 12, 13, 9, 45);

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

  // ---- UC-SP-021 Urgentタスクを更新する ----

  private static Task urgentTask() {
    return Task.registerUrgent(TASK_ID, SPRINT_ID, "本番障害の対応", null, NOW);
  }

  private static Task urgentTaskIn(TaskStatus status) {
    Task task = urgentTask();
    switch (status) {
      case TODO -> {}
      case IN_PROGRESS -> task.update(TaskStatus.IN_PROGRESS, null, NOW);
      case IN_REVIEW -> {
        task.update(TaskStatus.IN_PROGRESS, null, NOW);
        task.update(TaskStatus.IN_REVIEW, null, NOW);
      }
      case DONE -> {
        task.update(TaskStatus.IN_PROGRESS, null, NOW);
        task.update(TaskStatus.DONE, null, NOW);
      }
    }
    return task;
  }

  @Test
  @DisplayName("優先順位の最小値は1である（数値が小さいほど優先度が高い、INF-SP-10）")
  void shouldDefinePriorityMin() {
    assertThat(Task.PRIORITY_MIN).isEqualTo(1);
  }

  @Test
  @DisplayName("登録直後のUrgentタスクは、優先順位と完了日時が未設定で、Urgentタスクと判定される")
  void shouldRegisterWithoutPriorityAndCompletedAt() {
    Task task = urgentTask();

    assertThat(task.getPriority()).isNull();
    assertThat(task.getCompletedAt()).isNull();
    assertThat(task.isUrgent()).isTrue();
  }

  @Test
  @DisplayName("未着手のタスクを作業中に更新すると、状態・優先順位・更新日時が変わり、作成日時と完了日時は変わらない")
  void shouldUpdateTodoToInProgress() {
    Task task = urgentTask();

    task.update(TaskStatus.IN_PROGRESS, 2, LATER);

    assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(task.getPriority()).isEqualTo(2);
    assertThat(task.getUpdatedAt()).isEqualTo(LATER);
    assertThat(task.getCreatedAt()).isEqualTo(NOW);
    assertThat(task.getCompletedAt()).isNull();
  }

  @Test
  @DisplayName("作業中のタスクをレビュー中に更新すると、完了日時は設定されない")
  void shouldUpdateInProgressToInReviewWithoutCompletedAt() {
    Task task = urgentTaskIn(TaskStatus.IN_PROGRESS);

    task.update(TaskStatus.IN_REVIEW, null, LATER);

    assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_REVIEW);
    assertThat(task.getCompletedAt()).isNull();
  }

  @Test
  @DisplayName("レビュー中のタスクを作業中に差し戻せる")
  void shouldSendBackInReviewToInProgress() {
    Task task = urgentTaskIn(TaskStatus.IN_REVIEW);

    task.update(TaskStatus.IN_PROGRESS, null, LATER);

    assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(task.getCompletedAt()).isNull();
  }

  @Test
  @DisplayName("作業中のタスクを完了に更新すると、完了日時に更新日時が記録される")
  void shouldRecordCompletedAtWhenInProgressToDone() {
    Task task = urgentTaskIn(TaskStatus.IN_PROGRESS);

    task.update(TaskStatus.DONE, null, LATER);

    assertThat(task.getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(task.getCompletedAt()).isEqualTo(LATER);
    assertThat(task.getUpdatedAt()).isEqualTo(LATER);
  }

  @Test
  @DisplayName("レビュー中のタスクを完了に更新すると、完了日時に更新日時が記録される")
  void shouldRecordCompletedAtWhenInReviewToDone() {
    Task task = urgentTaskIn(TaskStatus.IN_REVIEW);

    task.update(TaskStatus.DONE, null, LATER);

    assertThat(task.getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(task.getCompletedAt()).isEqualTo(LATER);
  }

  @Test
  @DisplayName("完了済みのタスクで優先順位だけを更新しても、完了日時は最初に完了した日時のまま変わらない")
  void shouldKeepCompletedAtWhenDoneTaskUpdatedAgain() {
    Task task = urgentTaskIn(TaskStatus.IN_PROGRESS);
    task.update(TaskStatus.DONE, null, LATER);

    task.update(TaskStatus.DONE, 3, LATEST);

    assertThat(task.getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(task.getPriority()).isEqualTo(3);
    assertThat(task.getCompletedAt()).isEqualTo(LATER);
    assertThat(task.getUpdatedAt()).isEqualTo(LATEST);
  }

  @Test
  @DisplayName("状態を変えずに優先順位だけを更新できる（同じ状態の指定は遷移なしとして扱う）")
  void shouldUpdatePriorityWithSameStatus() {
    Task task = urgentTask();

    task.update(TaskStatus.TODO, 1, LATER);

    assertThat(task.getStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(task.getPriority()).isEqualTo(1);
    assertThat(task.getUpdatedAt()).isEqualTo(LATER);
  }

  @Test
  @DisplayName("優先順位にnullを指定すると、設定済みの優先順位がクリアされる")
  void shouldClearPriority() {
    Task task = urgentTask();
    task.update(TaskStatus.TODO, 2, LATER);

    task.update(TaskStatus.TODO, null, LATEST);

    assertThat(task.getPriority()).isNull();
  }

  @Test
  @DisplayName("定義されていない状態遷移はIllegalStateExceptionとなり、状態・優先順位・日時は変わらない（COND-SP-04）")
  void shouldRejectInvalidTransitions() {
    assertRejected(TaskStatus.TODO, TaskStatus.IN_REVIEW);
    assertRejected(TaskStatus.TODO, TaskStatus.DONE);
    assertRejected(TaskStatus.IN_PROGRESS, TaskStatus.TODO);
    assertRejected(TaskStatus.IN_REVIEW, TaskStatus.TODO);
    assertRejected(TaskStatus.DONE, TaskStatus.TODO);
    assertRejected(TaskStatus.DONE, TaskStatus.IN_PROGRESS);
    assertRejected(TaskStatus.DONE, TaskStatus.IN_REVIEW);
  }

  // ---- UC-SP-021・UC-SP-022 対象スプリントの Urgent タスクの判定 ----

  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);

  @Test
  @DisplayName("未削除で同じスプリントに所属するUrgentタスクは、そのスプリントの有効なUrgentタスクと判定される")
  void shouldBeActiveUrgentOfOwnSprint() {
    assertThat(urgentTask().isActiveUrgentOf(SPRINT_ID)).isTrue();
  }

  @Test
  @DisplayName("論理削除済みのUrgentタスクは、有効なUrgentタスクと判定されない")
  void shouldNotBeActiveUrgentWhenDeleted() {
    Task task = urgentTask();
    task.deletedAt = LATER;

    assertThat(task.isActiveUrgentOf(SPRINT_ID)).isFalse();
  }

  @Test
  @DisplayName("別のスプリントを指定したとき、有効なUrgentタスクと判定されない")
  void shouldNotBeActiveUrgentOfOtherSprint() {
    assertThat(urgentTask().isActiveUrgentOf(OTHER_SPRINT_ID)).isFalse();
  }

  @Test
  @DisplayName("種類がURGENT以外のタスクは、有効なUrgentタスクと判定されない")
  void shouldNotBeActiveUrgentWhenNotUrgentType() {
    for (TaskType type : TaskType.values()) {
      if (type == TaskType.URGENT) {
        continue;
      }
      Task task = urgentTask();
      task.taskType = type;

      assertThat(task.isActiveUrgentOf(SPRINT_ID)).as("%s", type).isFalse();
    }
  }

  private static void assertRejected(TaskStatus from, TaskStatus to) {
    Task task = urgentTaskIn(from);
    LocalDateTime completedAtBefore = task.getCompletedAt();

    assertThatThrownBy(() -> task.update(to, 5, LATEST))
        .as("%s -> %s", from, to)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(from.name())
        .hasMessageContaining(to.name());
    assertThat(task.getStatus()).isEqualTo(from);
    assertThat(task.getPriority()).isNull();
    assertThat(task.getUpdatedAt()).isEqualTo(NOW);
    assertThat(task.getCompletedAt()).isEqualTo(completedAtBefore);
  }
}
