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
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import undecided.agiloom.sprintExecution.spi.IncrementConfirmed;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("インクリメント完成確認コマンドサービスの単体テスト（UC-SP-015）")
class ConfirmIncrementCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(6001L);
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ASSIGNEE_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(9001L);
  private static final String NOTES = "受入テスト済み";
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 10, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private ActivityRepository activityRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private ConfirmIncrementCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new ConfirmIncrementCommandService(
            sprintRepository,
            sprintBacklogItemRepository,
            activityRepository,
            snowflakeIdGenerator,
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

  private SprintBacklogItem item(
      SnowflakeId sprintId, TaskStatus status, @Nullable LocalDateTime deletedAt) {
    return SprintBacklogItem.builder()
        .id(ITEM_ID)
        .sprintId(sprintId)
        .backlogItemId(BACKLOG_ITEM_ID)
        .workDescription("ログイン画面を実装する")
        .status(status)
        .assigneeId(ASSIGNEE_ID)
        .version(0L)
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private ConfirmIncrementCommand command(boolean definitionOfDoneSatisfied) {
    return ConfirmIncrementCommand.builder()
        .sprintId(SPRINT_ID)
        .sprintBacklogItemId(ITEM_ID)
        .definitionOfDoneSatisfied(definitionOfDoneSatisfied)
        .confirmationNotes(NOTES)
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  private void givenItem(TaskStatus status) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, status, null)));
  }

  private void givenConfirmable(TaskStatus status) {
    givenItem(status);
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

  private void assertNoSideEffects() {
    verify(sprintBacklogItemRepository, never()).save(any());
    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @ParameterizedTest
  @EnumSource(
      value = TaskStatus.class,
      names = {"IN_PROGRESS", "IN_REVIEW"})
  @DisplayName("完成の定義を満たすとき、項目を完了にしてClockの時刻で保存し、Sprint Backlog項目のIDを返す")
  void shouldConfirmIncrement(TaskStatus currentStatus) {
    givenConfirmable(currentStatus);

    SnowflakeId result = service.execute(command(true));

    assertThat(result).isEqualTo(ITEM_ID);
    SprintBacklogItem saved = capturedSavedItem();
    assertThat(saved.getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("完成確認したとき、完成確認のアクティビティを記録する")
  void shouldRecordActivity() {
    givenConfirmable(TaskStatus.IN_REVIEW);

    service.execute(command(true));

    Activity activity = capturedSavedActivity();
    assertThat(activity.getId()).isEqualTo(ACTIVITY_ID);
    assertThat(activity.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.INCREMENT_CONFIRMED);
    assertThat(activity.getDescription()).isEqualTo("IN_REVIEW → DONE");
    assertThat(activity.getTargetItemId()).isEqualTo(ITEM_ID);
    assertThat(activity.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("完成確認したとき、インクリメント完成確認イベントとアクティビティ記録イベントをこの順に1回ずつ発行する")
  void shouldPublishEvents() {
    givenConfirmable(TaskStatus.IN_PROGRESS);

    service.execute(command(true));

    List<Object> events = capturedEvents();
    assertThat(events).hasSize(2);
    assertThat(events.get(0))
        .isEqualTo(
            new IncrementConfirmed(
                ITEM_ID, SPRINT_ID, BACKLOG_ITEM_ID, ACTOR_ID, NOTES, FIXED_TIME));
    assertThat(events.get(1))
        .isEqualTo(
            new ActivityRecorded(
                ACTIVITY_ID,
                SPRINT_ID,
                ACTOR_ID,
                ActivityType.INCREMENT_CONFIRMED,
                "IN_PROGRESS → DONE",
                ITEM_ID,
                FIXED_TIME));
  }

  @Test
  @DisplayName("備考を省略したとき、イベントの備考はnullになる")
  void shouldPublishNullNotesWhenOmitted() {
    givenConfirmable(TaskStatus.IN_REVIEW);
    ConfirmIncrementCommand command = command(true);
    command.setConfirmationNotes(null);

    service.execute(command);

    assertThat(capturedEvents().get(0))
        .isEqualTo(
            new IncrementConfirmed(
                ITEM_ID, SPRINT_ID, BACKLOG_ITEM_ID, ACTOR_ID, null, FIXED_TIME));
  }

  @Test
  @DisplayName("備考が最大文字数ちょうどのとき、完成確認できる")
  void shouldAcceptNotesAtMaxLength() {
    givenConfirmable(TaskStatus.IN_REVIEW);
    ConfirmIncrementCommand command = command(true);
    String notes = "あ".repeat(IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH);
    command.setConfirmationNotes(notes);

    service.execute(command);

    assertThat(capturedSavedItem().getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(((IncrementConfirmed) capturedEvents().get(0)).confirmationNotes())
        .isEqualTo(notes);
  }

  @Test
  @DisplayName("完成の定義を満たさないとき、IllegalStateExceptionをスローし保存も記録も発行もしない（代替フロー4a）")
  void shouldRejectWhenDefinitionOfDoneNotSatisfied() {
    givenItem(TaskStatus.IN_REVIEW);

    assertThatThrownBy(() -> service.execute(command(false)))
        .isInstanceOf(IllegalStateException.class);

    assertNoSideEffects();
  }

  @ParameterizedTest
  @EnumSource(
      value = TaskStatus.class,
      names = {"TODO", "DONE"})
  @DisplayName("未着手または完了済みの項目のとき、IllegalStateExceptionをスローし保存も記録も発行もしない（COND-SP-04）")
  void shouldRejectUndefinedTransition(TaskStatus currentStatus) {
    givenItem(currentStatus);

    assertThatThrownBy(() -> service.execute(command(true)))
        .isInstanceOf(IllegalStateException.class);

    assertNoSideEffects();
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenSprintNotFound() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(true)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint not found: 1001");

    verifyNoInteractions(sprintBacklogItemRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(FIXED_TIME)));

    assertThatThrownBy(() -> service.execute(command(true)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint not found: 1001");

    verifyNoInteractions(sprintBacklogItemRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("Sprint Backlog項目が存在しないとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenItemNotFound() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(true)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint Backlog item not found: 6001");

    assertNoSideEffects();
  }

  @Test
  @DisplayName("Sprint Backlog項目が論理削除済みのとき、EntityNotFoundExceptionをスローする")
  void shouldThrowWhenItemDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, TaskStatus.IN_REVIEW, FIXED_TIME)));

    assertThatThrownBy(() -> service.execute(command(true)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint Backlog item not found: 6001");

    assertNoSideEffects();
  }

  @Test
  @DisplayName("Sprint Backlog項目が別のスプリントに属するとき、EntityNotFoundExceptionをスローし更新しない")
  void shouldThrowWhenItemBelongsToOtherSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(OTHER_SPRINT_ID, TaskStatus.IN_REVIEW, null)));

    assertThatThrownBy(() -> service.execute(command(true)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint Backlog item not found: 6001");

    assertNoSideEffects();
  }

  @Test
  @DisplayName("備考が最大文字数を超えるとき、IllegalArgumentExceptionをスローし対象を読み込まない")
  void shouldRejectNotesOverMaxLength() {
    ConfirmIncrementCommand command = command(true);
    command.setConfirmationNotes("あ".repeat(IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH + 1));

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);

    verifyNoInteractions(
        sprintRepository, sprintBacklogItemRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("完成の定義の充足が未指定のとき、IllegalArgumentExceptionをスローする")
  void shouldRejectNullDefinitionOfDoneSatisfied() {
    ConfirmIncrementCommand command = command(true);
    command.setDefinitionOfDoneSatisfied(null);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);

    verifyNoInteractions(
        sprintRepository, sprintBacklogItemRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("確認者が未指定のとき、IllegalArgumentExceptionをスローする")
  void shouldRejectNullActor() {
    ConfirmIncrementCommand command = command(true);
    command.setActorEmployeeId(null);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);

    verifyNoInteractions(
        sprintRepository, sprintBacklogItemRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントIDまたはSprint Backlog項目IDが未指定のとき、IllegalArgumentExceptionをスローする")
  void shouldRejectNullIds() {
    ConfirmIncrementCommand noSprint = command(true);
    noSprint.setSprintId(null);
    ConfirmIncrementCommand noItem = command(true);
    noItem.setSprintBacklogItemId(null);

    assertThatThrownBy(() -> service.execute(noSprint))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(noItem)).isInstanceOf(IllegalArgumentException.class);

    verifyNoInteractions(
        sprintRepository, sprintBacklogItemRepository, activityRepository, eventPublisher);
  }
}
