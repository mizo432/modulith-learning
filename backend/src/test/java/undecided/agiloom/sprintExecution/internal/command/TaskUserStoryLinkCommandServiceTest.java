package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskType;
import undecided.agiloom.sprintExecution.spi.TaskUserStoryLinked;
import undecided.agiloom.sprintExecution.spi.TaskUserStoryUnlinked;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("タスクとUser Storyの関連コマンドサービスの単体テスト（UC-SP-023）")
class TaskUserStoryLinkCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId STORY_X = SnowflakeId.of(5001L);
  private static final SnowflakeId STORY_Y = SnowflakeId.of(5002L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime LINKED_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private TaskRepository taskRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private TaskUserStoryLinkCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new TaskUserStoryLinkCommandService(
            sprintRepository,
            taskRepository,
            sprintBacklogItemRepository,
            eventPublisher,
            FIXED_CLOCK);
  }

  private Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3000L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  /** 登録日時 CREATED_AT の、User Story と関連していないタスク。 */
  private static Task unlinkedTask() {
    return Task.registerUrgent(TASK_ID, SPRINT_ID, "本番障害の対応", null, CREATED_AT);
  }

  /** LINKED_AT に指定した User Story と関連付けたタスク。 */
  private static Task taskLinkedTo(SnowflakeId backlogItemId) {
    Task task = unlinkedTask();
    task.linkUserStory(backlogItemId, LINKED_AT);
    return task;
  }

  private LinkTaskUserStoryCommand.LinkTaskUserStoryCommandBuilder linkCommand() {
    return LinkTaskUserStoryCommand.builder()
        .sprintId(SPRINT_ID)
        .taskId(TASK_ID)
        .backlogItemId(STORY_X)
        .actorEmployeeId(ACTOR_ID);
  }

  private UnlinkTaskUserStoryCommand.UnlinkTaskUserStoryCommandBuilder unlinkCommand() {
    return UnlinkTaskUserStoryCommand.builder()
        .sprintId(SPRINT_ID)
        .taskId(TASK_ID)
        .actorEmployeeId(ACTOR_ID);
  }

  private void givenSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
  }

  private void givenTask(Task task) {
    givenSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
  }

  /** スプリントに、指定した User Story を持つ未削除の Sprint Backlog項目があるかを返すようにする。 */
  private void givenUserStoryInSprint(SnowflakeId backlogItemId, boolean exists) {
    when(sprintBacklogItemRepository.existsBySprintIdAndBacklogItemIdAndDeletedAtIsNull(
            SPRINT_ID, backlogItemId))
        .thenReturn(exists);
  }

  private void givenSaveReturnsArgument() {
    when(taskRepository.save(any(Task.class))).thenAnswer(i -> i.getArgument(0));
  }

  private Task capturedSavedTask() {
    ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
    verify(taskRepository).save(captor.capture());
    return captor.getValue();
  }

  private <T> T capturedEvent(Class<T> type) {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getAllValues()).hasSize(1);
    assertThat(captor.getValue()).isInstanceOf(type);
    return type.cast(captor.getValue());
  }

  private void assertNothingSavedOrPublished() {
    verify(taskRepository, never()).save(any(Task.class));
    verifyNoInteractions(eventPublisher);
  }

  // ==== 関連の設定（link） ====

  @Test
  @DisplayName("関連のないタスクに同じスプリントのUser Storyを関連付けたとき、User Story IDとClock由来の更新日時で保存し、タスクIDを返す")
  void shouldLinkUserStory() {
    givenTask(unlinkedTask());
    givenUserStoryInSprint(STORY_X, true);
    givenSaveReturnsArgument();

    SnowflakeId returned = service.link(linkCommand().build());

    assertThat(returned).isEqualTo(TASK_ID);
    Task saved = capturedSavedTask();
    assertThat(saved.getBacklogItemId()).isEqualTo(STORY_X);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("関連付けたとき、保存の後にTaskUserStoryLinkedを1回だけ発行し、関連先・直前の関連先なし・操作者・発生日時を含む")
  void shouldPublishLinkedEventAfterSave() {
    givenTask(unlinkedTask());
    givenUserStoryInSprint(STORY_X, true);
    givenSaveReturnsArgument();

    service.link(linkCommand().build());

    InOrder order = inOrder(taskRepository, eventPublisher);
    order.verify(taskRepository).save(any(Task.class));
    order.verify(eventPublisher).publishEvent(any(Object.class));
    TaskUserStoryLinked event = capturedEvent(TaskUserStoryLinked.class);
    assertThat(event.taskId()).isEqualTo(TASK_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.backlogItemId()).isEqualTo(STORY_X);
    assertThat(event.previousBacklogItemId()).isNull();
    assertThat(event.linkedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("別のUser Storyに関連済みのタスクに関連付けたとき、新しいUser Storyに置き換えて保存し、イベントの直前の関連先は元のUser Storyになる")
  void shouldReplaceLinkedUserStory() {
    givenTask(taskLinkedTo(STORY_X));
    givenUserStoryInSprint(STORY_Y, true);
    givenSaveReturnsArgument();

    service.link(linkCommand().backlogItemId(STORY_Y).build());

    assertThat(capturedSavedTask().getBacklogItemId()).isEqualTo(STORY_Y);
    TaskUserStoryLinked event = capturedEvent(TaskUserStoryLinked.class);
    assertThat(event.backlogItemId()).isEqualTo(STORY_Y);
    assertThat(event.previousBacklogItemId()).isEqualTo(STORY_X);
  }

  @Test
  @DisplayName("DBから復元した関連のないタスク（User Story IDがSnowflakeId.EMPTY）に関連付けたとき、イベントの直前の関連先はnullになる")
  void shouldPublishNullPreviousWhenRestoredTaskHadNoUserStory() {
    Task task = unlinkedTask();
    ReflectionTestUtils.setField(task, "backlogItemId", SnowflakeId.EMPTY);
    givenTask(task);
    givenUserStoryInSprint(STORY_X, true);
    givenSaveReturnsArgument();

    service.link(linkCommand().build());

    assertThat(capturedEvent(TaskUserStoryLinked.class).previousBacklogItemId()).isNull();
  }

  @Test
  @DisplayName("DBから復元した関連のないタスク（User Story IDがSnowflakeId.EMPTY）の関連を解除しようとしたとき、IllegalStateExceptionとなり保存・発行しない")
  void shouldRejectUnlinkingRestoredUnlinkedTask() {
    Task task = unlinkedTask();
    ReflectionTestUtils.setField(task, "backlogItemId", SnowflakeId.EMPTY);
    givenTask(task);

    assertThatThrownBy(() -> service.unlink(unlinkCommand().build()))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("種類がURGENT以外のタスクにも関連付けられる（対象タスクの種類は限定しない）")
  void shouldLinkTaskOfAnyType() {
    Task task = unlinkedTask();
    ReflectionTestUtils.setField(task, "taskType", TaskType.STORY);
    givenTask(task);
    givenUserStoryInSprint(STORY_X, true);
    givenSaveReturnsArgument();

    service.link(linkCommand().build());

    assertThat(capturedSavedTask().getBacklogItemId()).isEqualTo(STORY_X);
  }

  @Test
  @DisplayName("関連済みと同じUser Storyを関連付けようとしたとき、IllegalStateExceptionとなり保存・発行しない")
  void shouldRejectLinkingSameUserStory() {
    Task task = taskLinkedTo(STORY_X);
    givenTask(task);
    // 存在確認と重複判定の順序は契約にしないため、存在確認が呼ばれなくても失敗させない
    lenient()
        .when(
            sprintBacklogItemRepository.existsBySprintIdAndBacklogItemIdAndDeletedAtIsNull(
                SPRINT_ID, STORY_X))
        .thenReturn(true);

    assertThatThrownBy(() -> service.link(linkCommand().build()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(task.getBacklogItemId()).isEqualTo(STORY_X);
    assertThat(task.getUpdatedAt()).isEqualTo(LINKED_AT);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("User Storyが対象スプリントの未削除のSprint Backlog項目にないとき、EntityNotFoundExceptionとなり関連は変わらず保存・発行しない")
  void shouldThrowNotFoundWhenUserStoryNotInSprint() {
    Task task = unlinkedTask();
    givenTask(task);
    givenUserStoryInSprint(STORY_X, false);

    assertThatThrownBy(() -> service.link(linkCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(task.getBacklogItemId()).isNull();
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("スプリントID・タスクID・User Story ID・操作者のいずれかが未指定のとき、IllegalArgumentExceptionとなり何も参照・保存・発行しない")
  void shouldRejectLinkMissingRequired() {
    assertLinkRejectedAsInvalid(linkCommand().sprintId(null).build());
    assertLinkRejectedAsInvalid(linkCommand().taskId(null).build());
    assertLinkRejectedAsInvalid(linkCommand().backlogItemId(null).build());
    assertLinkRejectedAsInvalid(linkCommand().actorEmployeeId(null).build());
  }

  private void assertLinkRejectedAsInvalid(LinkTaskUserStoryCommand command) {
    assertThatThrownBy(() -> service.link(command)).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(taskRepository, sprintBacklogItemRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが存在しない・論理削除済みのとき、関連付けはEntityNotFoundExceptionとなり保存・発行しない")
  void shouldThrowNotFoundOnLinkWhenSprintMissingOrDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(sprint(LocalDateTime.of(2026, 12, 5, 9, 0))));

    assertThatThrownBy(() -> service.link(linkCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertThatThrownBy(() -> service.link(linkCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("タスクが存在しないとき、関連付けはEntityNotFoundExceptionとなり保存・発行しない")
  void shouldThrowNotFoundOnLinkWhenTaskMissing() {
    givenSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.link(linkCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("タスクが論理削除済みのとき、関連付けはEntityNotFoundExceptionとなり関連は変わらず保存・発行しない")
  void shouldThrowNotFoundOnLinkWhenTaskDeleted() {
    Task task = unlinkedTask();
    ReflectionTestUtils.setField(task, "deletedAt", LocalDateTime.of(2026, 12, 5, 9, 0));
    givenTask(task);

    assertThatThrownBy(() -> service.link(linkCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(task.getBacklogItemId()).isNull();
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("タスクが別のスプリントに所属するとき、関連付けはEntityNotFoundExceptionとなり関連は変わらず保存・発行しない")
  void shouldThrowNotFoundOnLinkWhenTaskInOtherSprint() {
    Task task = Task.registerUrgent(TASK_ID, OTHER_SPRINT_ID, "別スプリントのタスク", null, CREATED_AT);
    givenTask(task);

    assertThatThrownBy(() -> service.link(linkCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(task.getBacklogItemId()).isNull();
    assertNothingSavedOrPublished();
  }

  // ==== 関連の解除（unlink） ====

  @Test
  @DisplayName("関連済みのタスクの関連を解除したとき、User Story IDをnull・更新日時をClock由来の日時にして保存し、タスクIDを返す")
  void shouldUnlinkUserStory() {
    givenTask(taskLinkedTo(STORY_X));
    givenSaveReturnsArgument();

    SnowflakeId returned = service.unlink(unlinkCommand().build());

    assertThat(returned).isEqualTo(TASK_ID);
    Task saved = capturedSavedTask();
    assertThat(saved.getBacklogItemId()).isNull();
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("関連を解除したとき、保存の後にTaskUserStoryUnlinkedを1回だけ発行し、解除したUser Story・操作者・発生日時を含む")
  void shouldPublishUnlinkedEventAfterSave() {
    givenTask(taskLinkedTo(STORY_X));
    givenSaveReturnsArgument();

    service.unlink(unlinkCommand().build());

    InOrder order = inOrder(taskRepository, eventPublisher);
    order.verify(taskRepository).save(any(Task.class));
    order.verify(eventPublisher).publishEvent(any(Object.class));
    TaskUserStoryUnlinked event = capturedEvent(TaskUserStoryUnlinked.class);
    assertThat(event.taskId()).isEqualTo(TASK_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.backlogItemId()).isEqualTo(STORY_X);
    assertThat(event.unlinkedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("関連のないタスクの関連を解除しようとしたとき、IllegalStateExceptionとなり保存・発行しない")
  void shouldRejectUnlinkingWhenNotLinked() {
    Task task = unlinkedTask();
    givenTask(task);

    assertThatThrownBy(() -> service.unlink(unlinkCommand().build()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(task.getUpdatedAt()).isEqualTo(CREATED_AT);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("スプリントID・タスクID・操作者のいずれかが未指定のとき、解除はIllegalArgumentExceptionとなり何も参照・保存・発行しない")
  void shouldRejectUnlinkMissingRequired() {
    assertUnlinkRejectedAsInvalid(unlinkCommand().sprintId(null).build());
    assertUnlinkRejectedAsInvalid(unlinkCommand().taskId(null).build());
    assertUnlinkRejectedAsInvalid(unlinkCommand().actorEmployeeId(null).build());
  }

  private void assertUnlinkRejectedAsInvalid(UnlinkTaskUserStoryCommand command) {
    assertThatThrownBy(() -> service.unlink(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(taskRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが存在しない・論理削除済みのとき、解除はEntityNotFoundExceptionとなり保存・発行しない")
  void shouldThrowNotFoundOnUnlinkWhenSprintMissingOrDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(sprint(LocalDateTime.of(2026, 12, 5, 9, 0))));

    assertThatThrownBy(() -> service.unlink(unlinkCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertThatThrownBy(() -> service.unlink(unlinkCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("タスクが存在しない・論理削除済み・別スプリント所属のとき、解除はEntityNotFoundExceptionとなり関連は変わらず保存・発行しない")
  void shouldThrowNotFoundOnUnlinkWhenTaskNotActiveInSprint() {
    Task deleted = taskLinkedTo(STORY_X);
    ReflectionTestUtils.setField(deleted, "deletedAt", LocalDateTime.of(2026, 12, 6, 9, 0));
    Task other = Task.registerUrgent(TASK_ID, OTHER_SPRINT_ID, "別スプリントのタスク", null, CREATED_AT);
    other.linkUserStory(STORY_X, LINKED_AT);
    givenSprint();
    when(taskRepository.findById(TASK_ID))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(deleted))
        .thenReturn(Optional.of(other));

    for (int i = 0; i < 3; i++) {
      assertThatThrownBy(() -> service.unlink(unlinkCommand().build()))
          .as("call %d", i)
          .isInstanceOf(EntityNotFoundException.class);
    }
    assertThat(deleted.getBacklogItemId()).isEqualTo(STORY_X);
    assertThat(other.getBacklogItemId()).isEqualTo(STORY_X);
    assertNothingSavedOrPublished();
  }
}
