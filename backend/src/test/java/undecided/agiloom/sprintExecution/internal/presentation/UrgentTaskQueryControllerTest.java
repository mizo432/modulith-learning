package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.internal.query.UrgentTaskView;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UrgentTaskQueryControllerのテスト（UC-SP-022 Urgentタスクを参照する）")
class UrgentTaskQueryControllerTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 11, 15, 30);

  @Mock private TaskQueryService taskQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    // 新しいコントローラが SprintBoardExceptionHandler の対象に登録されていないと、400・404 が Problem Details にならない
    mockMvc =
        MockMvcBuilders.standaloneSetup(new UrgentTaskQueryController(taskQueryService))
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString()).contains("\"status\":" + status);
  }

  private static UrgentTaskView view(long taskId, String title, long... employeeIds) {
    Task task =
        Task.registerUrgent(
            SnowflakeId.of(taskId), SPRINT_ID, title, "決済APIが500を返す", CREATED_AT);
    List<TaskAssignment> assignments =
        Arrays.stream(employeeIds)
            .mapToObj(
                employeeId ->
                    TaskAssignment.assign(
                        SnowflakeId.of(employeeId + 10_000L),
                        SnowflakeId.of(taskId),
                        SnowflakeId.of(employeeId),
                        CREATED_AT))
            .toList();
    return new UrgentTaskView(task, assignments);
  }

  private static UrgentTaskView doneView() {
    UrgentTaskView view = view(7002L, "ログイン不可の調査", 8101L, 8102L);
    view.task().update(TaskStatus.IN_PROGRESS, 1, UPDATED_AT);
    view.task().update(TaskStatus.DONE, 1, UPDATED_AT);
    return view;
  }

  // ---- 一覧 ----

  @Test
  @DisplayName("一覧を取得したとき、200でサービスの順序のまま返し、各要素に担当者IDの配列と優先順位を含める（IDは文字列）")
  void shouldListUrgentTasks() throws Exception {
    when(taskQueryService.findUrgentTasksBySprintId(SPRINT_ID))
        .thenReturn(List.of(doneView(), view(7001L, "本番障害の対応", 8103L)));

    MvcResult result = get("/api/v1/sprints/1001/urgent-tasks");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String body = result.getResponse().getContentAsString();
    assertThat(body)
        .startsWith("[")
        .contains("\"id\":\"7002\"")
        .contains("\"id\":\"7001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"taskType\":\"URGENT\"")
        .contains("\"assigneeIds\":[\"8101\",\"8102\"]")
        .contains("\"assigneeIds\":[\"8103\"]")
        .contains("\"priority\":1")
        .contains("\"priority\":null");
    assertThat(body.indexOf("\"id\":\"7002\"")).isLessThan(body.indexOf("\"id\":\"7001\""));
  }

  @Test
  @DisplayName("Urgentタスクが無いとき、200で空配列を返す")
  void shouldReturnEmptyList() throws Exception {
    when(taskQueryService.findUrgentTasksBySprintId(SPRINT_ID)).thenReturn(List.of());

    MvcResult result = get("/api/v1/sprints/1001/urgent-tasks");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).isEqualTo("[]");
  }

  @Test
  @DisplayName("スプリントが存在しないとき、一覧取得は404のProblem Detailsを返す")
  void shouldReturn404WhenSprintNotFoundOnList() throws Exception {
    when(taskQueryService.findUrgentTasksBySprintId(SPRINT_ID))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = get("/api/v1/sprints/1001/urgent-tasks");

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("スプリントIDが数値でないとき、一覧取得は400のProblem Detailsを返し、サービスを呼ばない")
  void shouldReturn400WhenSprintIdIsNotNumericOnList() throws Exception {
    MvcResult result = get("/api/v1/sprints/abc/urgent-tasks");

    assertProblem(result, 400);
    verifyNoInteractions(taskQueryService);
  }

  // ---- 詳細 ----

  @Test
  @DisplayName("詳細を取得したとき、200で全項目（担当者IDの配列・優先順位・完了日時を含む）を返す")
  void shouldGetUrgentTask() throws Exception {
    when(taskQueryService.getUrgentTask(SPRINT_ID, SnowflakeId.of(7002L))).thenReturn(doneView());

    MvcResult result = get("/api/v1/sprints/1001/urgent-tasks/7002");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .startsWith("{")
        .contains("\"id\":\"7002\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"title\":\"ログイン不可の調査\"")
        .contains("\"description\":\"決済APIが500を返す\"")
        .contains("\"taskType\":\"URGENT\"")
        .contains("\"status\":\"DONE\"")
        .contains("\"assigneeIds\":[\"8101\",\"8102\"]")
        .contains("\"priority\":1")
        .contains("\"completedAt\":")
        .doesNotContain("\"completedAt\":null")
        .contains("\"createdAt\":")
        .contains("\"updatedAt\":");
  }

  @Test
  @DisplayName("タスクが存在しないとき、詳細取得は404のProblem Detailsを返す")
  void shouldReturn404WhenTaskNotFound() throws Exception {
    when(taskQueryService.getUrgentTask(SPRINT_ID, SnowflakeId.of(7009L)))
        .thenThrow(new EntityNotFoundException("Task not found: 7009"));

    MvcResult result = get("/api/v1/sprints/1001/urgent-tasks/7009");

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Task not found: 7009");
  }

  @Test
  @DisplayName("タスクIDが数値でないとき、詳細取得は400のProblem Detailsを返し、サービスを呼ばない")
  void shouldReturn400WhenTaskIdIsNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/sprints/1001/urgent-tasks/xyz");

    assertProblem(result, 400);
    verifyNoInteractions(taskQueryService);
  }

  @Test
  @DisplayName("スプリントIDが数値でないとき、詳細取得は400のProblem Detailsを返し、サービスを呼ばない")
  void shouldReturn400WhenSprintIdIsNotNumericOnDetail() throws Exception {
    MvcResult result = get("/api/v1/sprints/abc/urgent-tasks/7001");

    assertProblem(result, 400);
    verifyNoInteractions(taskQueryService);
  }
}
