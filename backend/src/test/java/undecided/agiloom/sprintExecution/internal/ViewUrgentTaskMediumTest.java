package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.internal.query.UrgentTaskView;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.agiloom.sprintExecution.spi.TaskType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Urgentタスク参照の統合テスト（UC-SP-022）")
class ViewUrgentTaskMediumTest {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final SnowflakeId EMPLOYEE_A = SnowflakeId.of(8101L);
  private static final SnowflakeId EMPLOYEE_B = SnowflakeId.of(8102L);
  private static final SnowflakeId EMPLOYEE_C = SnowflakeId.of(8103L);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private TaskQueryService taskQueryService;
  @Autowired private TaskRepository taskRepository;
  @Autowired private TaskAssignmentRepository taskAssignmentRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 975_000L;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    taskAssignmentRepository.deleteAll();
    taskRepository.deleteAll();
  }

  private SnowflakeId createSprint(@Nullable LocalDateTime deletedAt) {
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
            .createdAt(BASE)
            .updatedAt(BASE)
            .deletedAt(deletedAt)
            .build());
    return id;
  }

  /** テストデータの Task を作る。種類・削除は登録後の値を INSERT 前に書き換えて作る（本番に該当の操作がないため）。 */
  private SnowflakeId createTask(
      SnowflakeId id,
      SnowflakeId sprintId,
      String title,
      @Nullable Integer priority,
      LocalDateTime createdAt,
      TaskType taskType,
      @Nullable LocalDateTime deletedAt,
      SnowflakeId... assignees) {
    Task task = Task.registerUrgent(id, sprintId, title, "説明", createdAt);
    if (priority != null) {
      task.update(TaskStatus.TODO, priority, createdAt);
    }
    ReflectionTestUtils.setField(task, "taskType", taskType);
    ReflectionTestUtils.setField(task, "deletedAt", deletedAt);
    taskRepository.save(task);
    for (SnowflakeId employeeId : assignees) {
      taskAssignmentRepository.save(
          TaskAssignment.assign(SnowflakeId.of(nextId++), id, employeeId, createdAt));
    }
    return id;
  }

  private SnowflakeId createUrgentTask(
      SnowflakeId sprintId, String title, @Nullable Integer priority, SnowflakeId... assignees) {
    return createTask(
        SnowflakeId.of(nextId++),
        sprintId,
        title,
        priority,
        BASE,
        TaskType.URGENT,
        null,
        assignees);
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private static List<SnowflakeId> assigneeIds(UrgentTaskView view) {
    return view.assignments().stream().map(TaskAssignment::getEmployeeId).toList();
  }

  // ---- 一覧（サービス） ----

  @Test
  @DisplayName("一覧は対象スプリントの未削除のURGENTタスクだけを返し、別スプリント・論理削除済み・URGENT以外を含めない")
  void shouldListOnlyActiveUrgentTasksOfSprint() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId otherSprintId = createSprint(null);
    SnowflakeId urgent = createUrgentTask(sprintId, "本番障害の対応", 1, EMPLOYEE_A);
    createTask(
        SnowflakeId.of(nextId++), sprintId, "Story", 1, BASE, TaskType.STORY, null, EMPLOYEE_B);
    createTask(
        SnowflakeId.of(nextId++), sprintId, "保守", 1, BASE, TaskType.MAINTENANCE, null);
    createTask(
        SnowflakeId.of(nextId++),
        sprintId,
        "削除済み",
        1,
        BASE,
        TaskType.URGENT,
        BASE.plusHours(1),
        EMPLOYEE_C);
    createUrgentTask(otherSprintId, "別スプリント", 1, EMPLOYEE_A);
    flushAndClear();

    List<UrgentTaskView> result = taskQueryService.findUrgentTasksBySprintId(sprintId);

    assertThat(result).extracting(view -> view.task().getId()).containsExactly(urgent);
  }

  @Test
  @DisplayName("一覧の各タスクには、そのタスク自身の担当者と優先順位が付く（担当者なしは空）")
  void shouldAttachOwnAssigneesAndPriorityToEachTask() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId twoAssignees = createUrgentTask(sprintId, "二人で対応", 1, EMPLOYEE_A, EMPLOYEE_B);
    SnowflakeId oneAssignee = createUrgentTask(sprintId, "一人で対応", 2, EMPLOYEE_C);
    SnowflakeId unassigned = createUrgentTask(sprintId, "未割り当て", 3);
    flushAndClear();

    List<UrgentTaskView> result = taskQueryService.findUrgentTasksBySprintId(sprintId);

    assertThat(result).hasSize(3);
    UrgentTaskView first = result.get(0);
    assertThat(first.task().getId()).isEqualTo(twoAssignees);
    assertThat(first.task().getPriority()).isEqualTo(1);
    assertThat(assigneeIds(first)).containsExactlyInAnyOrder(EMPLOYEE_A, EMPLOYEE_B);
    UrgentTaskView second = result.get(1);
    assertThat(second.task().getId()).isEqualTo(oneAssignee);
    assertThat(second.task().getPriority()).isEqualTo(2);
    assertThat(assigneeIds(second)).containsExactly(EMPLOYEE_C);
    UrgentTaskView third = result.get(2);
    assertThat(third.task().getId()).isEqualTo(unassigned);
    assertThat(third.task().getPriority()).isEqualTo(3);
    assertThat(third.assignments()).isEmpty();
  }

  /** 並び順は仕様に定めがなく、計画での設計判断（優先順位の昇順・未設定は最後、次に作成日時・IDの昇順）を固定する。 */
  @Test
  @DisplayName("一覧は優先順位の昇順（未設定は最後）、同じ優先順位は作成日時の昇順、さらにIDの昇順で並ぶ")
  void shouldOrderByPriorityNullsLastThenCreatedAtThenId() {
    SnowflakeId sprintId = createSprint(null);
    long base = nextId;
    nextId += 100;
    SnowflakeId noPriority =
        createTask(
            SnowflakeId.of(base + 1), sprintId, "未設定", null, BASE, TaskType.URGENT, null);
    SnowflakeId priority2 =
        createTask(
            SnowflakeId.of(base + 2),
            sprintId,
            "優先2",
            2,
            BASE.plusHours(1),
            TaskType.URGENT,
            null);
    SnowflakeId priority1Later =
        createTask(
            SnowflakeId.of(base + 3),
            sprintId,
            "優先1・後",
            1,
            BASE.plusHours(3),
            TaskType.URGENT,
            null);
    SnowflakeId priority1EarlierLargerId =
        createTask(
            SnowflakeId.of(base + 9),
            sprintId,
            "優先1・先・ID大",
            1,
            BASE.plusHours(2),
            TaskType.URGENT,
            null);
    SnowflakeId priority1EarlierSmallerId =
        createTask(
            SnowflakeId.of(base + 5),
            sprintId,
            "優先1・先・ID小",
            1,
            BASE.plusHours(2),
            TaskType.URGENT,
            null);
    flushAndClear();

    List<UrgentTaskView> result = taskQueryService.findUrgentTasksBySprintId(sprintId);

    assertThat(result)
        .extracting(view -> view.task().getId())
        .containsExactly(
            priority1EarlierSmallerId,
            priority1EarlierLargerId,
            priority1Later,
            priority2,
            noPriority);
  }

  @Test
  @DisplayName("Urgentタスクが無いスプリントの一覧は空である")
  void shouldReturnEmptyList() {
    SnowflakeId sprintId = createSprint(null);
    createTask(SnowflakeId.of(nextId++), sprintId, "Story", null, BASE, TaskType.STORY, null);
    flushAndClear();

    assertThat(taskQueryService.findUrgentTasksBySprintId(sprintId)).isEmpty();
  }

  @Test
  @DisplayName("スプリントが存在しない、または論理削除済みのとき、一覧取得はEntityNotFoundExceptionとなる")
  void shouldThrowNotFoundOnListWhenSprintMissingOrDeleted() {
    SnowflakeId deletedSprint = createSprint(BASE.plusDays(1));
    createUrgentTask(deletedSprint, "削除済みスプリントのタスク", 1);
    SnowflakeId missingSprint = SnowflakeId.of(nextId++);
    flushAndClear();

    assertThatThrownBy(() -> taskQueryService.findUrgentTasksBySprintId(missingSprint))
        .isInstanceOf(EntityNotFoundException.class);
    assertThatThrownBy(() -> taskQueryService.findUrgentTasksBySprintId(deletedSprint))
        .isInstanceOf(EntityNotFoundException.class);
  }

  // ---- 詳細（サービス） ----

  @Test
  @DisplayName("詳細は担当者と優先順位を含めてUrgentタスクを返す")
  void shouldGetUrgentTaskWithAssigneesAndPriority() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = createUrgentTask(sprintId, "本番障害の対応", 1, EMPLOYEE_A, EMPLOYEE_B);
    createUrgentTask(sprintId, "別のタスク", 2, EMPLOYEE_C);
    flushAndClear();

    UrgentTaskView result = taskQueryService.getUrgentTask(sprintId, taskId);

    assertThat(result.task().getId()).isEqualTo(taskId);
    assertThat(result.task().getSprintId()).isEqualTo(sprintId);
    assertThat(result.task().getTitle()).isEqualTo("本番障害の対応");
    assertThat(result.task().getTaskType()).isEqualTo(TaskType.URGENT);
    assertThat(result.task().getPriority()).isEqualTo(1);
    assertThat(assigneeIds(result)).containsExactlyInAnyOrder(EMPLOYEE_A, EMPLOYEE_B);
  }

  @Test
  @DisplayName("存在しない・論理削除済み・別スプリント所属・URGENT以外のタスクの詳細は、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundOnDetailForMissingDeletedOtherSprintOrNonUrgentTask() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId otherSprintId = createSprint(null);
    SnowflakeId missing = SnowflakeId.of(nextId++);
    SnowflakeId deleted =
        createTask(
            SnowflakeId.of(nextId++),
            sprintId,
            "削除済み",
            1,
            BASE,
            TaskType.URGENT,
            BASE.plusHours(1));
    SnowflakeId inOtherSprint = createUrgentTask(otherSprintId, "別スプリント", 1);
    SnowflakeId story =
        createTask(SnowflakeId.of(nextId++), sprintId, "Story", 1, BASE, TaskType.STORY, null);
    flushAndClear();

    for (SnowflakeId taskId : List.of(missing, deleted, inOtherSprint, story)) {
      assertThatThrownBy(() -> taskQueryService.getUrgentTask(sprintId, taskId))
          .as("taskId=%s", taskId.value())
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessageContaining("Task not found: " + taskId.value());
    }
  }

  @Test
  @DisplayName("スプリントが存在しない、または論理削除済みのとき、詳細取得はEntityNotFoundExceptionとなる")
  void shouldThrowNotFoundOnDetailWhenSprintMissingOrDeleted() {
    SnowflakeId deletedSprint = createSprint(BASE.plusDays(1));
    SnowflakeId taskInDeletedSprint = createUrgentTask(deletedSprint, "削除済みスプリントのタスク", 1);
    SnowflakeId missingSprint = SnowflakeId.of(nextId++);
    flushAndClear();

    assertThatThrownBy(() -> taskQueryService.getUrgentTask(deletedSprint, taskInDeletedSprint))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found");
    assertThatThrownBy(() -> taskQueryService.getUrgentTask(missingSprint, taskInDeletedSprint))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found");
  }

  // ---- API（実際のコントローラ・例外ハンドラの配線） ----

  @Test
  @DisplayName("GET 一覧は200で、URGENTタスクだけを担当者ID（文字列）と優先順位付きで返す")
  void shouldListUrgentTasksViaApi() throws Exception {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = createUrgentTask(sprintId, "本番障害の対応", 1, EMPLOYEE_A);
    SnowflakeId storyId =
        createTask(SnowflakeId.of(nextId++), sprintId, "Story", 1, BASE, TaskType.STORY, null);
    flushAndClear();

    MvcResult result =
        mockMvc.perform(get("/api/v1/sprints/" + sprintId.value() + "/urgent-tasks")).andReturn();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .startsWith("[")
        .contains("\"id\":\"" + taskId.value() + "\"")
        .contains("\"sprintId\":\"" + sprintId.value() + "\"")
        .contains("\"assigneeIds\":[\"8101\"]")
        .contains("\"priority\":1")
        .doesNotContain("\"id\":\"" + storyId.value() + "\"");
  }

  @Test
  @DisplayName("GET 詳細は200で、担当者ID（文字列）と優先順位を含むタスクを返す")
  void shouldGetUrgentTaskViaApi() throws Exception {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = createUrgentTask(sprintId, "本番障害の対応", 2, EMPLOYEE_B);
    flushAndClear();

    MvcResult result =
        mockMvc
            .perform(
                get("/api/v1/sprints/" + sprintId.value() + "/urgent-tasks/" + taskId.value()))
            .andReturn();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .startsWith("{")
        .contains("\"id\":\"" + taskId.value() + "\"")
        .contains("\"title\":\"本番障害の対応\"")
        .contains("\"taskType\":\"URGENT\"")
        .contains("\"status\":\"TODO\"")
        .contains("\"assigneeIds\":[\"8102\"]")
        .contains("\"priority\":2");
  }

  @Test
  @DisplayName("GET 詳細で存在しないタスク、または存在しないスプリントを指定すると、404のProblem Detailsを返す")
  void shouldReturn404ProblemViaApi() throws Exception {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId story =
        createTask(SnowflakeId.of(nextId++), sprintId, "Story", 1, BASE, TaskType.STORY, null);
    SnowflakeId missingSprint = SnowflakeId.of(nextId++);
    flushAndClear();

    assertProblem(
        mockMvc
            .perform(get("/api/v1/sprints/" + sprintId.value() + "/urgent-tasks/" + story.value()))
            .andReturn(),
        404);
    assertProblem(
        mockMvc
            .perform(get("/api/v1/sprints/" + missingSprint.value() + "/urgent-tasks"))
            .andReturn(),
        404);
  }

  @Test
  @DisplayName("GET でスプリントIDまたはタスクIDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturn400ProblemViaApi() throws Exception {
    assertProblem(mockMvc.perform(get("/api/v1/sprints/abc/urgent-tasks")).andReturn(), 400);
    assertProblem(mockMvc.perform(get("/api/v1/sprints/abc/urgent-tasks/1")).andReturn(), 400);
    assertProblem(mockMvc.perform(get("/api/v1/sprints/1/urgent-tasks/xyz")).andReturn(), 400);
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString()).contains("\"status\":" + status);
  }
}
