package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import jakarta.persistence.EntityManager;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.query.SprintBacklogItemQueryService;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.IncrementConfirmed;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * インクリメント完成確認 API（POST
 * /api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/increment-confirmation、UC-SP-015、#1073）の統合テスト。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  ConfirmIncrementEndpointMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("インクリメント完成確認エンドポイントの統合テスト（UC-SP-015）")
class ConfirmIncrementEndpointMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    IncrementEventRecorder incrementEventRecorder() {
      return new IncrementEventRecorder();
    }
  }

  static class IncrementEventRecorder {
    @EventListener
    void on(IncrementConfirmed event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ActivityRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ASSIGNEE_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private SprintBacklogItemQueryService sprintBacklogItemQueryService;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private ActivityRepository activityRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 980_000L;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    activityRepository.deleteAll();
    sprintBacklogItemRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint() {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(raw + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.ACTIVE)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return id;
  }

  private SnowflakeId createItem(SnowflakeId sprintId, TaskStatus status) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            sprintId,
            SnowflakeId.of(7001L),
            "ログイン画面を実装する",
            status,
            ASSIGNEE_ID,
            CREATED_AT,
            CREATED_AT,
            null));
    flushAndClear();
    return id;
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private MvcResult confirm(SnowflakeId sprintId, SnowflakeId itemId, String body)
      throws Exception {
    return mockMvc
        .perform(
            post(
                    "/api/v1/sprints/{sprintId}/backlog-items/{itemId}/increment-confirmation",
                    String.valueOf(sprintId.value()),
                    String.valueOf(itemId.value()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static String body(boolean definitionOfDoneSatisfied) {
    return "{\"definitionOfDoneSatisfied\":"
        + definitionOfDoneSatisfied
        + ",\"confirmationNotes\":\"受入テスト済み\",\"actorEmployeeId\":\""
        + ACTOR_ID.value()
        + "\"}";
  }

  private SprintBacklogItem reload(SnowflakeId itemId) {
    return sprintBacklogItemQueryService.findById(itemId).orElseThrow();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("完成の定義を満たすとき、200で完了の項目を返し、DBが完了に更新されversionが加算される")
  void shouldConfirmIncrementAndPersist() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.IN_REVIEW);
    Long versionBefore = reload(itemId).getVersion();
    entityManager.clear();

    MvcResult result = confirm(sprintId, itemId, body(true));
    flushAndClear();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"" + itemId.value() + "\"")
        .contains("\"status\":\"DONE\"");
    SprintBacklogItem found = reload(itemId);
    assertThat(found.getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(found.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(found.getUpdatedAt()).isAfter(CREATED_AT);
    assertThat(found.getVersion()).isEqualTo(versionBefore + 1);
  }

  @Test
  @DisplayName("完成確認したとき、完成確認のアクティビティがDBに記録される")
  void shouldPersistActivity() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.IN_PROGRESS);

    confirm(sprintId, itemId, body(true));
    flushAndClear();

    List<Activity> activities = activityRepository.findBySprintId(sprintId);
    assertThat(activities).hasSize(1);
    Activity activity = activities.get(0);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.INCREMENT_CONFIRMED);
    assertThat(activity.getDescription()).isEqualTo("IN_PROGRESS → DONE");
    assertThat(activity.getTargetItemId()).isEqualTo(itemId);
  }

  @Test
  @DisplayName("完成確認したとき、IncrementConfirmedとActivityRecordedイベントがこの順に発行される")
  void shouldPublishEvents() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.IN_REVIEW);

    confirm(sprintId, itemId, body(true));

    assertThat(RECORDED_EVENTS).hasSize(2);
    assertThat(RECORDED_EVENTS.get(0)).isInstanceOf(IncrementConfirmed.class);
    IncrementConfirmed confirmed = (IncrementConfirmed) RECORDED_EVENTS.get(0);
    assertThat(confirmed.sprintBacklogItemId()).isEqualTo(itemId);
    assertThat(confirmed.sprintId()).isEqualTo(sprintId);
    assertThat(confirmed.backlogItemId()).isEqualTo(SnowflakeId.of(7001L));
    assertThat(confirmed.confirmedBy()).isEqualTo(ACTOR_ID);
    assertThat(confirmed.confirmationNotes()).isEqualTo("受入テスト済み");
    assertThat(confirmed.occurredAt()).isNotNull();
    assertThat(RECORDED_EVENTS.get(1)).isInstanceOf(ActivityRecorded.class);
    ActivityRecorded activityRecorded = (ActivityRecorded) RECORDED_EVENTS.get(1);
    assertThat(activityRecorded.activityType()).isEqualTo(ActivityType.INCREMENT_CONFIRMED);
    assertThat(activityRecorded.targetItemId()).isEqualTo(itemId);
  }

  @Test
  @DisplayName("完成の定義を満たさないとき、409のProblem Detailsとなり、状態もアクティビティも変わらずイベントも発行されない")
  void shouldReturnConflictWhenDefinitionOfDoneNotSatisfied() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.IN_REVIEW);

    MvcResult result = confirm(sprintId, itemId, body(false));
    entityManager.clear();

    assertProblem(result, 409);
    SprintBacklogItem found = reload(itemId);
    assertThat(found.getStatus()).isEqualTo(TaskStatus.IN_REVIEW);
    assertThat(found.getUpdatedAt()).isEqualTo(CREATED_AT);
    assertThat(activityRepository.findBySprintId(sprintId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("完了済みの項目を完成確認するとき、409のProblem Detailsとなり、イベントは発行されない")
  void shouldReturnConflictWhenAlreadyDone() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.DONE);

    MvcResult result = confirm(sprintId, itemId, body(true));
    entityManager.clear();

    assertProblem(result, 409);
    assertThat(activityRepository.findBySprintId(sprintId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("Sprint Backlog項目が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenItemMissing() throws Exception {
    SnowflakeId sprintId = createSprint();

    MvcResult result = confirm(sprintId, SnowflakeId.of(nextId++), body(true));

    assertProblem(result, 404);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("備考が最大文字数を超えるとき、400のProblem Detailsとなり状態は変わらない")
  void shouldReturnBadRequestWhenNotesTooLong() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, TaskStatus.IN_REVIEW);
    String notes = "a".repeat(IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH + 1);

    MvcResult result =
        confirm(
            sprintId,
            itemId,
            "{\"definitionOfDoneSatisfied\":true,\"confirmationNotes\":\""
                + notes
                + "\",\"actorEmployeeId\":\"8002\"}");
    entityManager.clear();

    assertProblem(result, 400);
    assertThat(reload(itemId).getStatus()).isEqualTo(TaskStatus.IN_REVIEW);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
