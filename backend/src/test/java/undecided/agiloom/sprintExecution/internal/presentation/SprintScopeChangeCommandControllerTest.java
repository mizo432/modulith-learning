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
import undecided.agiloom.sprintExecution.internal.command.RecordSprintScopeChangeCommand;
import undecided.agiloom.sprintExecution.internal.command.RecordSprintScopeChangeCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintScopeChangeQueryService;
import undecided.agiloom.sprintExecution.spi.ScopeChangeType;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintScopeChangeCommandControllerのテスト（UC-SP-024 Sprint Scope Changeを記録する）")
class SprintScopeChangeCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"taskId":"7001","changeType":"ADD","reason":"本番障害のため","actorEmployeeId":"8002"}
      """;

  private static final SnowflakeId SCOPE_CHANGE_ID = SnowflakeId.of(9001L);
  private static final LocalDateTime CHANGED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);

  @Mock private RecordSprintScopeChangeCommandService recordSprintScopeChangeCommandService;
  @Mock private SprintScopeChangeQueryService sprintScopeChangeQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    SprintScopeChangeCommandController controller =
        new SprintScopeChangeCommandController(
            recordSprintScopeChangeCommandService, sprintScopeChangeQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/scope-changes")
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

  private void givenRecorded(ScopeChangeType type, @Nullable String reason) {
    when(recordSprintScopeChangeCommandService.execute(any())).thenReturn(SCOPE_CHANGE_ID);
    when(sprintScopeChangeQueryService.findById(SCOPE_CHANGE_ID))
        .thenReturn(
            Optional.of(
                SprintScopeChange.record(
                    SCOPE_CHANGE_ID,
                    SnowflakeId.of(1001L),
                    SnowflakeId.of(7001L),
                    type,
                    reason,
                    SnowflakeId.of(8002L),
                    CHANGED_AT)));
  }

  private RecordSprintScopeChangeCommand capturedCommand() {
    ArgumentCaptor<RecordSprintScopeChangeCommand> captor =
        ArgumentCaptor.forClass(RecordSprintScopeChangeCommand.class);
    verify(recordSprintScopeChangeCommandService).execute(captor.capture());
    return captor.getValue();
  }

  // ---- 正常系（C-ADD / C-REMOVE / C-REASON） ----

  @Test
  @DisplayName("追加を記録したとき、200で記録内容を返し（IDは文字列）、パスと本文の値でコマンドを実行する")
  void shouldRecordAdd() throws Exception {
    givenRecorded(ScopeChangeType.ADD, "本番障害のため");

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"9001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"taskId\":\"7001\"")
        .contains("\"changeType\":\"ADD\"")
        .contains("\"reason\":\"本番障害のため\"")
        .contains("\"changedBy\":\"8002\"")
        .contains("\"changedAt\":");
    RecordSprintScopeChangeCommand command = capturedCommand();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getTaskId()).isEqualTo(SnowflakeId.of(7001L));
    assertThat(command.getChangeType()).isEqualTo(ScopeChangeType.ADD);
    assertThat(command.getReason()).isEqualTo("本番障害のため");
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("理由を省略して削除を記録したとき、理由nullのREMOVEコマンドとなり、reasonはnullで返る")
  void shouldRecordRemoveWithoutReason() throws Exception {
    givenRecorded(ScopeChangeType.REMOVE, null);

    MvcResult result =
        post("1001", "{\"taskId\":\"7001\",\"changeType\":\"REMOVE\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"changeType\":\"REMOVE\"")
        .contains("\"reason\":null");
    RecordSprintScopeChangeCommand command = capturedCommand();
    assertThat(command.getChangeType()).isEqualTo(ScopeChangeType.REMOVE);
    assertThat(command.getReason()).isNull();
  }

  @Test
  @DisplayName("理由が最大文字数ちょうどのとき、コマンドを実行する")
  void shouldAcceptMaxLengthReason() throws Exception {
    String reason = "a".repeat(SprintScopeChange.REASON_MAX_LENGTH);
    givenRecorded(ScopeChangeType.ADD, reason);

    MvcResult result =
        post(
            "1001",
            "{\"taskId\":\"7001\",\"changeType\":\"ADD\",\"reason\":\""
                + reason
                + "\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedCommand().getReason()).hasSize(SprintScopeChange.REASON_MAX_LENGTH);
  }

  // ---- 入力不正（C-400） ----

  @Test
  @DisplayName("理由が最大文字数を超えるとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenReasonTooLong() throws Exception {
    String reason = "a".repeat(SprintScopeChange.REASON_MAX_LENGTH + 1);

    assertProblem(
        post(
            "1001",
            "{\"taskId\":\"7001\",\"changeType\":\"ADD\",\"reason\":\""
                + reason
                + "\",\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(recordSprintScopeChangeCommandService);
  }

  @Test
  @DisplayName("タスクID・変更種別・操作者が未入力または空白のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenRequiredMissing() throws Exception {
    assertProblem(post("1001", "{\"changeType\":\"ADD\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(
        post("1001", "{\"taskId\":\" \",\"changeType\":\"ADD\",\"actorEmployeeId\":\"8002\"}"),
        400);
    assertProblem(post("1001", "{\"taskId\":\"7001\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "{\"taskId\":\"7001\",\"changeType\":\"ADD\"}"), 400);
    assertProblem(
        post("1001", "{\"taskId\":\"7001\",\"changeType\":\"ADD\",\"actorEmployeeId\":\" \"}"),
        400);
    verifyNoInteractions(recordSprintScopeChangeCommandService);
  }

  @Test
  @DisplayName("定義されていない変更種別（UPDATE・表示ラベル）のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenChangeTypeUnknown() throws Exception {
    assertProblem(
        post(
            "1001", "{\"taskId\":\"7001\",\"changeType\":\"UPDATE\",\"actorEmployeeId\":\"8002\"}"),
        400);
    assertProblem(
        post("1001", "{\"taskId\":\"7001\",\"changeType\":\"追加\",\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(recordSprintScopeChangeCommandService);
  }

  @Test
  @DisplayName("スプリントID・タスクID・操作者IDのいずれかが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(post("abc", VALID_BODY), 400);
    assertProblem(
        post("1001", "{\"taskId\":\"x\",\"changeType\":\"ADD\",\"actorEmployeeId\":\"8002\"}"),
        400);
    assertProblem(
        post("1001", "{\"taskId\":\"7001\",\"changeType\":\"ADD\",\"actorEmployeeId\":\"x\"}"),
        400);
    verifyNoInteractions(recordSprintScopeChangeCommandService);
  }

  @Test
  @DisplayName("本文が読み取れないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenBodyMalformed() throws Exception {
    assertProblem(post("1001", "{"), 400);
    verifyNoInteractions(recordSprintScopeChangeCommandService);
  }

  @Test
  @DisplayName("サービスが入力不正と判定したとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnIllegalArgument() throws Exception {
    when(recordSprintScopeChangeCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("SprintScopeChange reason must be at most"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString())
        .contains("SprintScopeChange reason must be at most");
  }

  // ---- 対象なし（C-404）・状態不整合（C-409） ----

  @Test
  @DisplayName("スプリントまたはUrgentタスクが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(recordSprintScopeChangeCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Task not found: 7001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"title\":\"Not Found\"")
        .contains("Task not found: 7001");
  }

  @Test
  @DisplayName("最新の記録と矛盾する変更種別のとき、409のProblem Detailsを返す")
  void shouldReturnConflict() throws Exception {
    when(recordSprintScopeChangeCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Task is already added to the sprint scope: 7001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 409);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"title\":\"Conflict\"")
        .contains("Task is already added to the sprint scope: 7001");
  }
}
