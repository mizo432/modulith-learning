package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.sprintExecution.internal.command.RegisterImpedimentCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterImpedimentCommandService;
import undecided.agiloom.sprintExecution.internal.command.UpdateImpedimentCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateImpedimentCommandService;
import undecided.agiloom.sprintExecution.internal.query.ImpedimentQueryService;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ImpedimentCommandControllerのテスト（UC-SP-009 障害を登録する、UC-SP-010 障害を更新する）")
class ImpedimentCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"title":"テスト環境がダウンしている","description":"テストサーバーが起動しない",\
      "impact":"全テストが実行できない","assigneeId":"8001","actorEmployeeId":"8002"}
      """;

  private static final String VALID_UPDATE_BODY =
      """
      {"status":"IN_PROGRESS","assigneeId":"8003","actorEmployeeId":"8002"}
      """;

  @Mock private RegisterImpedimentCommandService registerImpedimentCommandService;
  @Mock private UpdateImpedimentCommandService updateImpedimentCommandService;
  @Mock private ImpedimentQueryService impedimentQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    ImpedimentCommandController controller =
        new ImpedimentCommandController(
            registerImpedimentCommandService,
            updateImpedimentCommandService,
            impedimentQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new ImpedimentExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/impediments")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String sprintId, String impedimentId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put(
                    "/api/v1/sprints/" + sprintId + "/impediments/" + impedimentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private Impediment impediment(SnowflakeId id, SnowflakeId assigneeId) {
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    return Impediment.builder()
        .id(id)
        .sprintId(SnowflakeId.of(1001L))
        .title("テスト環境がダウンしている")
        .description("テストサーバーが起動しない")
        .impact("全テストが実行できない")
        .assigneeId(assigneeId)
        .status(ImpedimentStatus.NEW)
        .version(0L)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }

  @Test
  @DisplayName("障害を登録したとき、200で登録した障害を返す（IDは文字列）")
  void shouldRegisterImpediment() throws Exception {
    SnowflakeId id = SnowflakeId.of(5001L);
    when(registerImpedimentCommandService.execute(any())).thenReturn(id);
    when(impedimentQueryService.findById(id))
        .thenReturn(Optional.of(impediment(id, SnowflakeId.of(8001L))));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"5001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"title\":\"テスト環境がダウンしている\"")
        .contains("\"description\":\"テストサーバーが起動しない\"")
        .contains("\"impact\":\"全テストが実行できない\"")
        .contains("\"assigneeId\":\"8001\"")
        .contains("\"status\":\"NEW\"")
        .contains("\"resolvedAt\":null");
    ArgumentCaptor<RegisterImpedimentCommand> captor =
        ArgumentCaptor.forClass(RegisterImpedimentCommand.class);
    verify(registerImpedimentCommandService).execute(captor.capture());
    RegisterImpedimentCommand command = captor.getValue();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getTitle()).isEqualTo("テスト環境がダウンしている");
    assertThat(command.getDescription()).isEqualTo("テストサーバーが起動しない");
    assertThat(command.getImpact()).isEqualTo("全テストが実行できない");
    assertThat(command.getAssigneeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("担当を指定しないとき、担当者なしのコマンドとなりassigneeIdはnullで返る")
  void shouldRegisterWithoutAssignee() throws Exception {
    SnowflakeId id = SnowflakeId.of(5001L);
    when(registerImpedimentCommandService.execute(any())).thenReturn(id);
    when(impedimentQueryService.findById(id)).thenReturn(Optional.of(impediment(id, null)));

    MvcResult result =
        post(
            "1001",
            "{\"title\":\"t\",\"description\":\"d\",\"impact\":\"i\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).contains("\"assigneeId\":null");
    ArgumentCaptor<RegisterImpedimentCommand> captor =
        ArgumentCaptor.forClass(RegisterImpedimentCommand.class);
    verify(registerImpedimentCommandService).execute(captor.capture());
    assertThat(captor.getValue().getAssigneeId()).isNull();
  }

  @Test
  @DisplayName("必須項目（タイトル・阻害要因・影響・操作者）が未入力のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenRequiredMissing() throws Exception {
    assertProblem(
        post("1001", "{\"description\":\"d\",\"impact\":\"i\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(
        post("1001", "{\"title\":\"t\",\"impact\":\"i\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(
        post("1001", "{\"title\":\"t\",\"description\":\"d\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(
        post("1001", "{\"title\":\"t\",\"description\":\"d\",\"impact\":\" \",\"actorEmployeeId\":\"8002\"}"),
        400);
    assertProblem(post("1001", "{\"title\":\"t\",\"description\":\"d\",\"impact\":\"i\"}"), 400);
    verifyNoInteractions(registerImpedimentCommandService);
  }

  @Test
  @DisplayName("阻害要因が最大文字数を超えるとき、400のProblem Detailsとなる")
  void shouldReturnBadRequestWhenDescriptionTooLong() throws Exception {
    String tooLong = "b".repeat(Impediment.DESCRIPTION_MAX_LENGTH + 1);

    MvcResult result =
        post(
            "1001",
            "{\"title\":\"t\",\"description\":\""
                + tooLong
                + "\",\"impact\":\"i\",\"actorEmployeeId\":\"8002\"}");

    assertProblem(result, 400);
    verifyNoInteractions(registerImpedimentCommandService);
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(post("abc", VALID_BODY), 400);
    assertProblem(
        post(
            "1001",
            "{\"title\":\"t\",\"description\":\"d\",\"impact\":\"i\",\"assigneeId\":\"x\",\"actorEmployeeId\":\"8002\"}"),
        400);
    assertProblem(
        post(
            "1001",
            "{\"title\":\"t\",\"description\":\"d\",\"impact\":\"i\",\"actorEmployeeId\":\"x\"}"),
        400);
    verifyNoInteractions(registerImpedimentCommandService);
  }

  @Test
  @DisplayName("本文が読み取れないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenBodyMalformed() throws Exception {
    assertProblem(post("1001", "{"), 400);
    verifyNoInteractions(registerImpedimentCommandService);
  }

  @Test
  @DisplayName("サービスが入力不正と判定したとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnIllegalArgument() throws Exception {
    when(registerImpedimentCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Impediment title must not be empty"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString())
        .contains("Impediment title must not be empty");
  }

  @Test
  @DisplayName("スプリントが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(registerImpedimentCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  // ---- UC-SP-010 障害を更新する ----

  @Test
  @DisplayName("障害を更新したとき、200で更新後の障害を返し、パスと本文の内容でコマンドを実行する")
  void shouldUpdateImpediment() throws Exception {
    SnowflakeId id = SnowflakeId.of(5001L);
    when(updateImpedimentCommandService.execute(any())).thenReturn(id);
    Impediment updated = impediment(id, SnowflakeId.of(8003L));
    updated.changeResolution(
        ImpedimentStatus.IN_PROGRESS, SnowflakeId.of(8003L), LocalDateTime.of(2026, 12, 9, 11, 0));
    when(impedimentQueryService.findById(id)).thenReturn(Optional.of(updated));

    MvcResult result = put("1001", "5001", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"5001\"")
        .contains("\"assigneeId\":\"8003\"")
        .contains("\"status\":\"IN_PROGRESS\"");
    ArgumentCaptor<UpdateImpedimentCommand> captor =
        ArgumentCaptor.forClass(UpdateImpedimentCommand.class);
    verify(updateImpedimentCommandService).execute(captor.capture());
    UpdateImpedimentCommand command = captor.getValue();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getImpedimentId()).isEqualTo(id);
    assertThat(command.getStatus()).isEqualTo(ImpedimentStatus.IN_PROGRESS);
    assertThat(command.getAssigneeId()).isEqualTo(SnowflakeId.of(8003L));
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("更新で担当を省略したとき、担当者なしのコマンドとなる")
  void shouldUpdateWithoutAssignee() throws Exception {
    SnowflakeId id = SnowflakeId.of(5001L);
    when(updateImpedimentCommandService.execute(any())).thenReturn(id);
    when(impedimentQueryService.findById(id)).thenReturn(Optional.of(impediment(id, null)));

    MvcResult result = put("1001", "5001", "{\"status\":\"NEW\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    ArgumentCaptor<UpdateImpedimentCommand> captor =
        ArgumentCaptor.forClass(UpdateImpedimentCommand.class);
    verify(updateImpedimentCommandService).execute(captor.capture());
    assertThat(captor.getValue().getAssigneeId()).isNull();
  }

  @Test
  @DisplayName("更新で解消状況・操作者が未入力、または解消状況が不正な値のとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestWhenUpdateInvalid() throws Exception {
    assertProblem(put("1001", "5001", "{\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(put("1001", "5001", "{\"status\":\"NEW\"}"), 400);
    assertProblem(put("1001", "5001", "{\"status\":\"DONE\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(put("1001", "5001", "{"), 400);
    verifyNoInteractions(updateImpedimentCommandService);
  }

  @Test
  @DisplayName("更新でIDが数値でないとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestWhenUpdateIdInvalid() throws Exception {
    assertProblem(put("abc", "5001", VALID_UPDATE_BODY), 400);
    assertProblem(put("1001", "abc", VALID_UPDATE_BODY), 400);
    assertProblem(
        put("1001", "5001", "{\"status\":\"NEW\",\"assigneeId\":\"x\",\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(updateImpedimentCommandService);
  }

  @Test
  @DisplayName("更新対象の障害が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundOnUpdate() throws Exception {
    when(updateImpedimentCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Impediment not found: 5001"));

    MvcResult result = put("1001", "5001", VALID_UPDATE_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Impediment not found: 5001");
  }

  @Test
  @DisplayName("状態遷移が不整合のとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnIllegalTransition() throws Exception {
    when(updateImpedimentCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Impediment cannot change status from NEW to RESOLVED"));

    MvcResult result = put("1001", "5001", VALID_UPDATE_BODY);

    assertProblem(result, 409);
    assertThat(result.getResponse().getContentAsString())
        .contains("Impediment cannot change status from NEW to RESOLVED");
  }

  @Test
  @DisplayName("同時更新で楽観ロックに失敗したとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnOptimisticLockFailure() throws Exception {
    when(updateImpedimentCommandService.execute(any()))
        .thenThrow(new OptimisticLockingFailureException("conflict"));

    assertProblem(put("1001", "5001", VALID_UPDATE_BODY), 409);
  }
}
