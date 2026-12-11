package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.command.UpdateUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UrgentTaskCommandControllerのテスト（UC-SP-020 Urgentタスクを登録する・UC-SP-021 Urgentタスクを更新する）")
class UrgentTaskCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"title":"本番障害の対応","description":"決済APIが500を返す","actorEmployeeId":"8002"}
      """;

  @Mock private RegisterUrgentTaskCommandService registerUrgentTaskCommandService;
  @Mock private UpdateUrgentTaskCommandService updateUrgentTaskCommandService;
  @Mock private TaskQueryService taskQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    UrgentTaskCommandController controller =
        new UrgentTaskCommandController(
            registerUrgentTaskCommandService, updateUrgentTaskCommandService, taskQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/urgent-tasks")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString()).contains("\"status\":" + status);
  }

  private Task urgentTask(SnowflakeId id, @Nullable String description) {
    return Task.registerUrgent(
        id,
        SnowflakeId.of(1001L),
        "本番障害の対応",
        description,
        LocalDateTime.of(2026, 12, 11, 10, 0));
  }

  private RegisterUrgentTaskCommand capturedCommand() {
    ArgumentCaptor<RegisterUrgentTaskCommand> captor =
        ArgumentCaptor.forClass(RegisterUrgentTaskCommand.class);
    verify(registerUrgentTaskCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("Urgentタスクを登録したとき、200で登録したタスクを返す（IDは文字列、種類URGENT、状態TODO）")
  void shouldRegisterUrgentTask() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    when(registerUrgentTaskCommandService.execute(any())).thenReturn(id);
    when(taskQueryService.findById(id)).thenReturn(Optional.of(urgentTask(id, "決済APIが500を返す")));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"7001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"title\":\"本番障害の対応\"")
        .contains("\"description\":\"決済APIが500を返す\"")
        .contains("\"taskType\":\"URGENT\"")
        .contains("\"status\":\"TODO\"");
    RegisterUrgentTaskCommand command = capturedCommand();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getTitle()).isEqualTo("本番障害の対応");
    assertThat(command.getDescription()).isEqualTo("決済APIが500を返す");
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("説明を省略したとき、説明なしのコマンドとなりdescriptionはnullで返る")
  void shouldRegisterWithoutDescription() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    when(registerUrgentTaskCommandService.execute(any())).thenReturn(id);
    when(taskQueryService.findById(id)).thenReturn(Optional.of(urgentTask(id, null)));

    MvcResult result = post("1001", "{\"title\":\"本番障害の対応\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).contains("\"description\":null");
    assertThat(capturedCommand().getDescription()).isNull();
  }

  @Test
  @DisplayName("タイトルが最大文字数ちょうどのとき、コマンドを実行する")
  void shouldAcceptMaxLengthTitle() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    when(registerUrgentTaskCommandService.execute(any())).thenReturn(id);
    when(taskQueryService.findById(id)).thenReturn(Optional.of(urgentTask(id, null)));
    String title = "a".repeat(Task.TITLE_MAX_LENGTH);

    MvcResult result =
        post("1001", "{\"title\":\"" + title + "\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedCommand().getTitle()).hasSize(Task.TITLE_MAX_LENGTH);
  }

  @Test
  @DisplayName("タイトル・操作者が未入力または空白のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenRequiredMissing() throws Exception {
    assertProblem(post("1001", "{\"description\":\"d\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "{\"title\":\"\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "{\"title\":\" \",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "{\"title\":\"t\"}"), 400);
    assertProblem(post("1001", "{\"title\":\"t\",\"actorEmployeeId\":\" \"}"), 400);
    verifyNoInteractions(registerUrgentTaskCommandService);
  }

  @Test
  @DisplayName("タイトルまたは説明が最大文字数を超えるとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenTooLong() throws Exception {
    String tooLongTitle = "a".repeat(Task.TITLE_MAX_LENGTH + 1);
    String tooLongDescription = "b".repeat(Task.DESCRIPTION_MAX_LENGTH + 1);

    assertProblem(
        post("1001", "{\"title\":\"" + tooLongTitle + "\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(
        post(
            "1001",
            "{\"title\":\"t\",\"description\":\""
                + tooLongDescription
                + "\",\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(registerUrgentTaskCommandService);
  }

  @Test
  @DisplayName("スプリントIDまたは操作者IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(post("abc", VALID_BODY), 400);
    assertProblem(post("1001", "{\"title\":\"t\",\"actorEmployeeId\":\"x\"}"), 400);
    verifyNoInteractions(registerUrgentTaskCommandService);
  }

  @Test
  @DisplayName("本文が読み取れないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenBodyMalformed() throws Exception {
    assertProblem(post("1001", "{"), 400);
    verifyNoInteractions(registerUrgentTaskCommandService);
  }

  @Test
  @DisplayName("サービスが入力不正と判定したとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnIllegalArgument() throws Exception {
    when(registerUrgentTaskCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Task title must not be empty"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString())
        .contains("Task title must not be empty");
  }

  @Test
  @DisplayName("スプリントが存在しない（論理削除済みを含む）とき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(registerUrgentTaskCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"title\":\"Not Found\"")
        .contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("Urgentタスクを登録したとき、応答の担当者は空・優先順位と完了日時はnullで返る")
  void shouldReturnEmptyAssigneesAndNullPriorityOnRegister() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    when(registerUrgentTaskCommandService.execute(any())).thenReturn(id);
    when(taskQueryService.findById(id)).thenReturn(Optional.of(urgentTask(id, null)));
    when(taskQueryService.findAssignments(id)).thenReturn(List.of());

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"assigneeIds\":[]")
        .contains("\"priority\":null")
        .contains("\"completedAt\":null");
  }

  // ---- UC-SP-021 Urgentタスクを更新する ----

  private static final String VALID_UPDATE_BODY =
      """
      {"status":"IN_PROGRESS","assigneeIds":["8101","8103"],"priority":2,"actorEmployeeId":"8002"}
      """;

  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 12, 15, 30);

  private MvcResult put(String sprintId, String taskId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/sprints/" + sprintId + "/urgent-tasks/" + taskId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private UpdateUrgentTaskCommand capturedUpdateCommand() {
    ArgumentCaptor<UpdateUrgentTaskCommand> captor =
        ArgumentCaptor.forClass(UpdateUrgentTaskCommand.class);
    verify(updateUrgentTaskCommandService).execute(captor.capture());
    return captor.getValue();
  }

  private void givenUpdated(SnowflakeId id, Task task, List<TaskAssignment> assignments) {
    when(updateUrgentTaskCommandService.execute(any())).thenReturn(id);
    when(taskQueryService.findById(id)).thenReturn(Optional.of(task));
    when(taskQueryService.findAssignments(id)).thenReturn(assignments);
  }

  @Test
  @DisplayName("Urgentタスクを更新したとき、200で更新後のタスク（状態・担当者IDは文字列・優先順位）を返す")
  void shouldUpdateUrgentTask() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    Task task = urgentTask(id, null);
    task.update(TaskStatus.IN_PROGRESS, 2, UPDATED_AT);
    givenUpdated(
        id,
        task,
        List.of(
            TaskAssignment.assign(SnowflakeId.of(9101L), id, SnowflakeId.of(8101L), UPDATED_AT),
            TaskAssignment.assign(SnowflakeId.of(9103L), id, SnowflakeId.of(8103L), UPDATED_AT)));

    MvcResult result = put("1001", "7001", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"7001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"taskType\":\"URGENT\"")
        .contains("\"status\":\"IN_PROGRESS\"")
        .contains("\"assigneeIds\":[\"8101\",\"8103\"]")
        .contains("\"priority\":2")
        .contains("\"completedAt\":null");
    UpdateUrgentTaskCommand command = capturedUpdateCommand();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getTaskId()).isEqualTo(SnowflakeId.of(7001L));
    assertThat(command.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(command.getAssigneeIds())
        .containsExactly(SnowflakeId.of(8101L), SnowflakeId.of(8103L));
    assertThat(command.getPriority()).isEqualTo(2);
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("完了に更新したとき、応答に完了日時が含まれる")
  void shouldReturnCompletedAtWhenDone() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    Task task = urgentTask(id, null);
    task.update(TaskStatus.IN_PROGRESS, null, UPDATED_AT);
    task.update(TaskStatus.DONE, null, UPDATED_AT);
    givenUpdated(id, task, List.of());

    MvcResult result =
        put("1001", "7001", "{\"status\":\"DONE\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"status\":\"DONE\"")
        .doesNotContain("\"completedAt\":null");
    assertThat(task.getCompletedAt()).isEqualTo(UPDATED_AT);
  }

  @Test
  @DisplayName("担当者と優先順位を省略したとき、担当者なし・優先順位nullのコマンドとなる")
  void shouldUpdateWithoutAssigneesAndPriority() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    givenUpdated(id, urgentTask(id, null), List.of());

    MvcResult result =
        put("1001", "7001", "{\"status\":\"TODO\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"assigneeIds\":[]")
        .contains("\"priority\":null");
    UpdateUrgentTaskCommand command = capturedUpdateCommand();
    assertThat(command.getAssigneeIds()).isNullOrEmpty();
    assertThat(command.getPriority()).isNull();
  }

  @Test
  @DisplayName("優先順位が最小値ちょうどのとき、コマンドを実行する")
  void shouldAcceptPriorityMin() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    givenUpdated(id, urgentTask(id, null), List.of());

    MvcResult result =
        put(
            "1001",
            "7001",
            "{\"status\":\"TODO\",\"priority\":"
                + Task.PRIORITY_MIN
                + ",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedUpdateCommand().getPriority()).isEqualTo(Task.PRIORITY_MIN);
  }

  @Test
  @DisplayName("優先順位が最小値未満（0・負数）のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenPriorityBelowMin() throws Exception {
    assertProblem(
        put(
            "1001",
            "7001",
            "{\"status\":\"TODO\",\"priority\":"
                + (Task.PRIORITY_MIN - 1)
                + ",\"actorEmployeeId\":\"8002\"}"),
        400);
    assertProblem(
        put(
            "1001",
            "7001",
            "{\"status\":\"TODO\",\"priority\":-1,\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(updateUrgentTaskCommandService);
  }

  @Test
  @DisplayName("状態または操作者が未入力・空白のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenUpdateRequiredMissing() throws Exception {
    assertProblem(put("1001", "7001", "{\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(put("1001", "7001", "{\"status\":\"TODO\"}"), 400);
    assertProblem(
        put("1001", "7001", "{\"status\":\"TODO\",\"actorEmployeeId\":\" \"}"), 400);
    verifyNoInteractions(updateUrgentTaskCommandService);
  }

  @Test
  @DisplayName("定義されていない状態値のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenStatusUnknown() throws Exception {
    assertProblem(
        put("1001", "7001", "{\"status\":\"CANCELLED\",\"actorEmployeeId\":\"8002\"}"), 400);
    verifyNoInteractions(updateUrgentTaskCommandService);
  }

  @Test
  @DisplayName("スプリントID・タスクID・担当者ID・操作者IDのいずれかが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenUpdateIdInvalid() throws Exception {
    assertProblem(put("abc", "7001", VALID_UPDATE_BODY), 400);
    assertProblem(put("1001", "xyz", VALID_UPDATE_BODY), 400);
    assertProblem(
        put(
            "1001",
            "7001",
            "{\"status\":\"TODO\",\"assigneeIds\":[\"8101\",\"x\"],\"actorEmployeeId\":\"8002\"}"),
        400);
    assertProblem(
        put("1001", "7001", "{\"status\":\"TODO\",\"actorEmployeeId\":\"x\"}"), 400);
    verifyNoInteractions(updateUrgentTaskCommandService);
  }

  @Test
  @DisplayName("更新の本文が読み取れないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenUpdateBodyMalformed() throws Exception {
    assertProblem(put("1001", "7001", "{"), 400);
    verifyNoInteractions(updateUrgentTaskCommandService);
  }

  @Test
  @DisplayName("サービスが入力不正と判定したとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnUpdateIllegalArgument() throws Exception {
    when(updateUrgentTaskCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Task priority must be at least 1"));

    MvcResult result = put("1001", "7001", VALID_UPDATE_BODY);

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString())
        .contains("Task priority must be at least 1");
  }

  @Test
  @DisplayName("無効な状態遷移のとき、409のProblem Detailsを返す（COND-SP-04）")
  void shouldReturnConflictOnInvalidTransition() throws Exception {
    when(updateUrgentTaskCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Invalid status transition: TODO -> DONE"));

    MvcResult result =
        put("1001", "7001", "{\"status\":\"DONE\",\"actorEmployeeId\":\"8002\"}");

    assertProblem(result, 409);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"title\":\"Conflict\"")
        .contains("Invalid status transition: TODO -> DONE");
  }

  @Test
  @DisplayName("スプリントまたはタスクが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundOnUpdate() throws Exception {
    when(updateUrgentTaskCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Task not found: 7001"));

    MvcResult result = put("1001", "7001", VALID_UPDATE_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"title\":\"Not Found\"")
        .contains("Task not found: 7001");
  }
}
