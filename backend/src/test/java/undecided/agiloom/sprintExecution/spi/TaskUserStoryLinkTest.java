package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("TaskとUser Storyの関連のテスト（INF-SP-10、UC-SP-023）")
class TaskUserStoryLinkTest {

  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId STORY_X = SnowflakeId.of(5001L);
  private static final SnowflakeId STORY_Y = SnowflakeId.of(5002L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final LocalDateTime LATER = LocalDateTime.of(2026, 12, 12, 15, 30);
  private static final LocalDateTime LATEST = LocalDateTime.of(2026, 12, 13, 9, 45);

  private static Task task() {
    return Task.registerUrgent(TASK_ID, SPRINT_ID, "本番障害の対応", null, NOW);
  }

  private static Task linkedTo(SnowflakeId backlogItemId) {
    Task task = task();
    task.linkUserStory(backlogItemId, LATER);
    return task;
  }

  // ---- 関連は任意（BUC-SP-06 制約2） ----

  @Test
  @DisplayName("登録直後のタスクはUser Storyと関連していない")
  void shouldHaveNoUserStoryWhenRegistered() {
    assertThat(task().getBacklogItemId()).isNull();
  }

  // ---- 関連の設定 ----

  @Test
  @DisplayName("関連のないタスクにUser Storyを関連付けると、User Story IDと更新日時が設定され、他の項目は変わらない")
  void shouldLinkUserStory() {
    Task task = task();

    task.linkUserStory(STORY_X, LATER);

    assertThat(task.getBacklogItemId()).isEqualTo(STORY_X);
    assertThat(task.getUpdatedAt()).isEqualTo(LATER);
    assertThat(task.getCreatedAt()).isEqualTo(NOW);
    assertThat(task.getStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(task.getPriority()).isNull();
  }

  @Test
  @DisplayName("別のUser Storyに関連済みのタスクに関連付けると、新しいUser Storyに置き換わる")
  void shouldReplaceLinkedUserStory() {
    Task task = linkedTo(STORY_X);

    task.linkUserStory(STORY_Y, LATEST);

    assertThat(task.getBacklogItemId()).isEqualTo(STORY_Y);
    assertThat(task.getUpdatedAt()).isEqualTo(LATEST);
  }

  @Test
  @DisplayName("関連済みと同じUser Storyを関連付けると、IllegalStateExceptionとなり関連と更新日時は変わらない")
  void shouldRejectLinkingSameUserStory() {
    Task task = linkedTo(STORY_X);

    assertThatThrownBy(() -> task.linkUserStory(STORY_X, LATEST))
        .isInstanceOf(IllegalStateException.class);
    assertThat(task.getBacklogItemId()).isEqualTo(STORY_X);
    assertThat(task.getUpdatedAt()).isEqualTo(LATER);
  }

  // ---- 関連の解除 ----

  @Test
  @DisplayName("関連済みのタスクの関連を解除すると、User Story IDがnullになり更新日時が変わる。タスクは論理削除されない")
  void shouldUnlinkUserStory() {
    Task task = linkedTo(STORY_X);

    task.unlinkUserStory(LATEST);

    assertThat(task.getBacklogItemId()).isNull();
    assertThat(task.getUpdatedAt()).isEqualTo(LATEST);
    assertThat(task.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("関連のないタスクの関連を解除すると、IllegalStateExceptionとなり更新日時は変わらない")
  void shouldRejectUnlinkingWhenNotLinked() {
    Task task = task();

    assertThatThrownBy(() -> task.unlinkUserStory(LATER))
        .isInstanceOf(IllegalStateException.class);
    assertThat(task.getBacklogItemId()).isNull();
    assertThat(task.getUpdatedAt()).isEqualTo(NOW);
  }

  // ---- DB から復元した関連なしの状態（SnowflakeIdConverter は NULL 列を SnowflakeId.EMPTY に復元する） ----

  /** DB から読み込んだ、関連のないタスク（backlog_item_id が NULL の行）と同じ状態のタスク。 */
  private static Task restoredUnlinkedTask() {
    Task task = task();
    task.backlogItemId = SnowflakeId.EMPTY;
    return task;
  }

  @Test
  @DisplayName("DBから復元した関連のないタスク（User Story IDがSnowflakeId.EMPTY）の関連を解除すると、関連なしとしてIllegalStateExceptionとなる")
  void shouldRejectUnlinkingRestoredUnlinkedTask() {
    Task task = restoredUnlinkedTask();

    assertThatThrownBy(() -> task.unlinkUserStory(LATER))
        .isInstanceOf(IllegalStateException.class);
    assertThat(task.getUpdatedAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("DBから復元した関連のないタスクにUser Storyを関連付けると、関連が設定される")
  void shouldLinkRestoredUnlinkedTask() {
    Task task = restoredUnlinkedTask();

    task.linkUserStory(STORY_X, LATER);

    assertThat(task.getBacklogItemId()).isEqualTo(STORY_X);
    assertThat(task.getUpdatedAt()).isEqualTo(LATER);
  }

  // ---- 対象スプリントの有効なタスクの判定（種類を問わない） ----

  @Test
  @DisplayName("未削除で同じスプリントに所属するタスクは、そのスプリントの有効なタスクと判定される")
  void shouldBeActiveOfOwnSprint() {
    assertThat(task().isActiveOf(SPRINT_ID)).isTrue();
  }

  @Test
  @DisplayName("種類がURGENT以外でも、未削除で同じスプリントに所属するタスクは有効なタスクと判定される")
  void shouldBeActiveRegardlessOfTaskType() {
    for (TaskType type : TaskType.values()) {
      Task task = task();
      task.taskType = type;

      assertThat(task.isActiveOf(SPRINT_ID)).as("%s", type).isTrue();
    }
  }

  @Test
  @DisplayName("論理削除済みのタスクは、有効なタスクと判定されない")
  void shouldNotBeActiveWhenDeleted() {
    Task task = task();
    task.deletedAt = LATER;

    assertThat(task.isActiveOf(SPRINT_ID)).isFalse();
  }

  @Test
  @DisplayName("別のスプリントを指定したとき、有効なタスクと判定されない")
  void shouldNotBeActiveOfOtherSprint() {
    assertThat(task().isActiveOf(OTHER_SPRINT_ID)).isFalse();
  }
}
