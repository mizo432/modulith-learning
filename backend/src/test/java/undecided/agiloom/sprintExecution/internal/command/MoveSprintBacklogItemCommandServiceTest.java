package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.BoardUpdated;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ボード更新（Sprint Backlog項目の状態移動）コマンドサービスの単体テスト（UC-SP-008）")
class MoveSprintBacklogItemCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(6001L);
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ASSIGNEE_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(9001L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private ActivityRepository activityRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private MoveSprintBacklogItemCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new MoveSprintBacklogItemCommandService(
            sprintRepository,
            sprintBacklogItemRepository,
            activityRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private Sprint sprint(LocalDateTime deletedAt) {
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

  private SprintBacklogItem item(
      SnowflakeId sprintId, TaskStatus status, SnowflakeId assigneeId, LocalDateTime deletedAt) {
    return SprintBacklogItem.builder()
        .id(ITEM_ID)
        .sprintId(sprintId)
        .backlogItemId(BACKLOG_ITEM_ID)
        .workDescription("ログイン画面を実装する")
        .status(status)
        .assigneeId(assigneeId)
        .version(0L)
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private MoveSprintBacklogItemCommand command(TaskStatus targetStatus) {
    return MoveSprintBacklogItemCommand.builder()
        .sprintId(SPRINT_ID)
        .sprintBacklogItemId(ITEM_ID)
        .targetStatus(targetStatus)
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  private void givenItem(TaskStatus status, SnowflakeId assigneeId) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, status, assigneeId, null)));
  }

  private void givenMovable(TaskStatus status) {
    givenItem(status, ASSIGNEE_ID);
    when(sprintBacklogItemRepository.save(any(SprintBacklogItem.class)))
        .thenAnswer(i -> i.getArgument(0));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(ACTIVITY_ID);
    when(activityRepository.save(any(Activity.class))).thenAnswer(i -> i.getArgument(0));
  }

  private SprintBacklogItem capturedSavedItem() {
    ArgumentCaptor<SprintBacklogItem> captor = ArgumentCaptor.forClass(SprintBacklogItem.class);
    verify(sprintBacklogItemRepository).save(captor.capture());
    return captor.getValue();
  }

  private Activity capturedSavedActivity() {
    ArgumentCaptor<Activity> captor = ArgumentCaptor.forClass(Activity.class);
    verify(activityRepository).save(captor.capture());
    return captor.getValue();
  }

  private List<Object> capturedEvents() {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher, atLeastOnce()).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  @Test
  @DisplayName("許可された遷移のとき、状態を移動して保存し、Sprint Backlog項目のIDを返す")
  void shouldMoveStatus() {
    givenMovable(TaskStatus.IN_PROGRESS);

    SnowflakeId result = service.execute(command(TaskStatus.DONE));

    assertThat(result).isEqualTo(ITEM_ID);
    SprintBacklogItem saved = capturedSavedItem();
    assertThat(saved.getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("状態を移動したとき、ボード更新のアクティビティを記録する")
  void shouldRecordActivity() {
    givenMovable(TaskStatus.TODO);

    service.execute(command(TaskStatus.IN_PROGRESS));

    Activity activity = capturedSavedActivity();
    assertThat(activity.getId()).isEqualTo(ACTIVITY_ID);
    assertThat(activity.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.BOARD_UPDATED);
    assertThat(activity.getDescription()).isEqualTo("TODO → IN_PROGRESS");
    assertThat(activity.getTargetItemId()).isEqualTo(ITEM_ID);
    assertThat(activity.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("状態を移動したとき、ボード更新イベントとアクティビティ記録イベントをこの順に発行する")
  void shouldPublishEvents() {
    givenMovable(TaskStatus.IN_REVIEW);

    service.execute(command(TaskStatus.IN_PROGRESS));

    List<Object> events = capturedEvents();
    assertThat(events).hasSize(2);
    assertThat(events.get(0))
        .isEqualTo(
            new BoardUpdated(
                ITEM_ID,
                SPRINT_ID,
                BACKLOG_ITEM_ID,
                TaskStatus.IN_REVIEW,
                TaskStatus.IN_PROGRESS,
                ACTOR_ID,
                FIXED_TIME));
    assertThat(events.get(1))
        .isEqualTo(
            new ActivityRecorded(
                ACTIVITY_ID,
                SPRINT_ID,
                ACTOR_ID,
                ActivityType.BOARD_UPDATED,
                "IN_REVIEW → IN_PROGRESS",
                ITEM_ID,
                FIXED_TIME));
  }

  @Test
  @DisplayName("定義されていない状態遷移のとき、IllegalStateExceptionをスローし保存も発行もしない")
  void shouldRejectUndefinedTransition() {
    givenItem(TaskStatus.DONE, ASSIGNEE_ID);

    assertThatThrownBy(() -> service.execute(command(TaskStatus.IN_PROGRESS)))
        .isInstanceOf(IllegalStateException.class);

    verify(sprintBacklogItemRepository, never()).save(any());
    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("同じ状態への移動のとき、IllegalStateExceptionをスローする")
  void shouldRejectSameStatus() {
    givenItem(TaskStatus.IN_PROGRESS, ASSIGNEE_ID);

    assertThatThrownBy(() -> service.execute(command(TaskStatus.IN_PROGRESS)))
        .isInstanceOf(IllegalStateException.class);

    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("担当者が未設定のまま作業中へ移動するとき、IllegalStateExceptionをスローする（COND-SP-02）")
  void shouldRejectStartWithoutAssignee() {
    givenItem(TaskStatus.TODO, null);

    assertThatThrownBy(() -> service.execute(command(TaskStatus.IN_PROGRESS)))
        .isInstanceOf(IllegalStateException.class);

    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenSprintNotFound() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(TaskStatus.IN_PROGRESS)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint not found: 1001");

    verifyNoInteractions(sprintBacklogItemRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(FIXED_TIME)));

    assertThatThrownBy(() -> service.execute(command(TaskStatus.IN_PROGRESS)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint not found: 1001");
  }

  @Test
  @DisplayName("Sprint Backlog項目が存在しないとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenItemNotFound() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(TaskStatus.IN_PROGRESS)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint Backlog item not found: 6001");

    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("Sprint Backlog項目が論理削除済みのとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenItemDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, TaskStatus.TODO, ASSIGNEE_ID, FIXED_TIME)));

    assertThatThrownBy(() -> service.execute(command(TaskStatus.IN_PROGRESS)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint Backlog item not found: 6001");
  }

  @Test
  @DisplayName("Sprint Backlog項目が別のスプリントに属するとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenItemBelongsToOtherSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(OTHER_SPRINT_ID, TaskStatus.TODO, ASSIGNEE_ID, null)));

    assertThatThrownBy(() -> service.execute(command(TaskStatus.IN_PROGRESS)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint Backlog item not found: 6001");

    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("移動先の状態が未指定のとき、IllegalArgumentExceptionをスローする")
  void shouldRejectNullTargetStatus() {
    assertThatThrownBy(() -> service.execute(command(null)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("targetStatus");

    verifyNoInteractions(sprintRepository, sprintBacklogItemRepository, eventPublisher);
  }

  @Test
  @DisplayName("操作者が未指定のとき、IllegalArgumentExceptionをスローする")
  void shouldRejectNullActor() {
    MoveSprintBacklogItemCommand command = command(TaskStatus.IN_PROGRESS);
    command.setActorEmployeeId(null);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("actorEmployeeId");

    verifyNoInteractions(sprintRepository, sprintBacklogItemRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントIDまたはSprint Backlog項目IDが未指定のとき、IllegalArgumentExceptionをスローする")
  void shouldRejectNullIds() {
    MoveSprintBacklogItemCommand noSprint = command(TaskStatus.IN_PROGRESS);
    noSprint.setSprintId(null);
    MoveSprintBacklogItemCommand noItem = command(TaskStatus.IN_PROGRESS);
    noItem.setSprintBacklogItemId(null);

    assertThatThrownBy(() -> service.execute(noSprint))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(noItem)).isInstanceOf(IllegalArgumentException.class);
  }
}
