package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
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
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UrgentTaskCommandControllerのテスト（UC-SP-020 Urgentタスクを登録する）")
class UrgentTaskCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"title":"本番障害の対応","description":"決済APIが500を返す","actorEmployeeId":"8002"}
      """;

  @Mock private RegisterUrgentTaskCommandService registerUrgentTaskCommandService;
  @Mock private TaskQueryService taskQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    UrgentTaskCommandController controller =
        new UrgentTaskCommandController(registerUrgentTaskCommandService, taskQueryService);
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
}
