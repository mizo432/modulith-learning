package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.command.MoveSprintBacklogItemCommand;
import undecided.agiloom.sprintExecution.internal.command.MoveSprintBacklogItemCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintBacklogItemQueryService;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.BoardUpdated;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  MoveSprintBacklogItemMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("ボード更新（Sprint Backlog項目の状態移動）の統合テスト（UC-SP-008）")
class MoveSprintBacklogItemMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    BoardEventRecorder boardEventRecorder() {
      return new BoardEventRecorder();
    }
  }

  static class BoardEventRecorder {
    @EventListener
    void on(BoardUpdated event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ActivityRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ASSIGNEE_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);

  @Autowired private MoveSprintBacklogItemCommandService moveSprintBacklogItemCommandService;
  @Autowired private SprintBacklogItemQueryService sprintBacklogItemQueryService;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private ActivityRepository activityRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 930_000L;

  @BeforeEach
  void setUp() {
    activityRepository.deleteAll();
    sprintBacklogItemRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint() {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(raw + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.ACTIVE)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(now)
            .updatedAt(now)
            .build());
    return id;
  }

  private SnowflakeId createItem(SnowflakeId sprintId, TaskStatus status, SnowflakeId assigneeId) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 9, 0);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            sprintId,
            SnowflakeId.of(7001L),
            "ログイン画面を実装する",
            status,
            assigneeId,
            createdAt,
            createdAt,
            null));
    entityManager.flush();
    entityManager.clear();
    return id;
  }

  private MoveSprintBacklogItemCommand move(
      SnowflakeId sprintId, SnowflakeId itemId, TaskStatus targetStatus) {
    return MoveSprintBacklogItemCommand.builder()
        .sprintId(sprintId)
        .sprintBacklogItemId(itemId)
        .targetStatus(targetStatus)
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  @Test
  @DisplayName("状態を移動したとき、DBに反映され、作成日時は変わらずversionが加算される")
  void shouldPersistMovedStatus() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.TODO, ASSIGNEE_ID);
    SprintBacklogItem before = sprintBacklogItemQueryService.findById(itemId).orElseThrow();
    LocalDateTime createdAt = before.getCreatedAt();
    Long versionBefore = before.getVersion();
    entityManager.clear();

    SnowflakeId id =
        moveSprintBacklogItemCommandService.execute(
            move(sprintId, itemId, TaskStatus.IN_PROGRESS));
    entityManager.flush();
    entityManager.clear();

    assertThat(id).isEqualTo(itemId);
    SprintBacklogItem found = sprintBacklogItemQueryService.findById(itemId).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(found.getCreatedAt()).isEqualTo(createdAt);
    assertThat(found.getUpdatedAt()).isAfter(createdAt);
    assertThat(found.getVersion()).isEqualTo(versionBefore + 1);
  }

  @Test
  @DisplayName("状態を移動したとき、ボード更新のアクティビティがDBに記録される")
  void shouldPersistActivity() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.IN_PROGRESS, ASSIGNEE_ID);

    moveSprintBacklogItemCommandService.execute(move(sprintId, itemId, TaskStatus.IN_REVIEW));
    entityManager.flush();
    entityManager.clear();

    List<Activity> activities = activityRepository.findBySprintId(sprintId);
    assertThat(activities).hasSize(1);
    Activity activity = activities.get(0);
    assertThat(activity.getId()).isNotNull();
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.BOARD_UPDATED);
    assertThat(activity.getDescription()).isEqualTo("IN_PROGRESS → IN_REVIEW");
    assertThat(activity.getTargetItemId()).isEqualTo(itemId);
    assertThat(activity.getCreatedAt()).isNotNull();
  }

  @Test
  @DisplayName("状態を移動したとき、BoardUpdatedとActivityRecordedイベントが発行される")
  void shouldPublishEvents() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.IN_REVIEW, ASSIGNEE_ID);

    moveSprintBacklogItemCommandService.execute(move(sprintId, itemId, TaskStatus.DONE));

    assertThat(RECORDED_EVENTS).hasSize(2);
    assertThat(RECORDED_EVENTS.get(0)).isInstanceOf(BoardUpdated.class);
    BoardUpdated boardUpdated = (BoardUpdated) RECORDED_EVENTS.get(0);
    assertThat(boardUpdated.sprintBacklogItemId()).isEqualTo(itemId);
    assertThat(boardUpdated.sprintId()).isEqualTo(sprintId);
    assertThat(boardUpdated.oldStatus()).isEqualTo(TaskStatus.IN_REVIEW);
    assertThat(boardUpdated.newStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(boardUpdated.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(RECORDED_EVENTS.get(1)).isInstanceOf(ActivityRecorded.class);
    ActivityRecorded activityRecorded = (ActivityRecorded) RECORDED_EVENTS.get(1);
    assertThat(activityRecorded.activityType()).isEqualTo(ActivityType.BOARD_UPDATED);
    assertThat(activityRecorded.targetItemId()).isEqualTo(itemId);
  }

  @Test
  @DisplayName("定義されていない状態遷移のとき、IllegalStateExceptionとなり状態もアクティビティも変わらない")
  void shouldRejectUndefinedTransition() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.TODO, ASSIGNEE_ID);

    assertThatThrownBy(
            () ->
                moveSprintBacklogItemCommandService.execute(
                    move(sprintId, itemId, TaskStatus.DONE)))
        .isInstanceOf(IllegalStateException.class);
    entityManager.clear();

    assertThat(sprintBacklogItemQueryService.findById(itemId).orElseThrow().getStatus())
        .isEqualTo(TaskStatus.TODO);
    assertThat(activityRepository.findBySprintId(sprintId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別スプリントのSprint Backlog項目を指定したとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundForItemOfOtherSprint() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId otherSprintId = createSprint();
    SnowflakeId itemId = createItem(otherSprintId, TaskStatus.TODO, ASSIGNEE_ID);

    assertThatThrownBy(
            () ->
                moveSprintBacklogItemCommandService.execute(
                    move(sprintId, itemId, TaskStatus.IN_PROGRESS)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
