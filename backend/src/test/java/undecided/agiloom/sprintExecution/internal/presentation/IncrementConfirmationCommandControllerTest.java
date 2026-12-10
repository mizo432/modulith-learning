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
import undecided.agiloom.sprintExecution.internal.command.ConfirmIncrementCommand;
import undecided.agiloom.sprintExecution.internal.command.ConfirmIncrementCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintBacklogItemQueryService;
import undecided.agiloom.sprintExecution.spi.IncrementConfirmed;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("IncrementConfirmationCommandControllerのテスト（UC-SP-015 インクリメントを完成確認する）")
class IncrementConfirmationCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"definitionOfDoneSatisfied":true,"confirmationNotes":"受入テスト済み","actorEmployeeId":"8002"}
      """;

  @Mock private ConfirmIncrementCommandService confirmIncrementCommandService;
  @Mock private SprintBacklogItemQueryService sprintBacklogItemQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    IncrementConfirmationCommandController controller =
        new IncrementConfirmationCommandController(
            confirmIncrementCommandService, sprintBacklogItemQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String itemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/"
                        + sprintId
                        + "/backlog-items/"
                        + itemId
                        + "/increment-confirmation")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"status\":" + status)
        .contains("\"title\":")
        .contains("\"detail\":");
  }

  private ConfirmIncrementCommand capturedCommand() {
    ArgumentCaptor<ConfirmIncrementCommand> captor =
        ArgumentCaptor.forClass(ConfirmIncrementCommand.class);
    verify(confirmIncrementCommandService).execute(captor.capture());
    return captor.getValue();
  }

  private void givenConfirmed() {
    SnowflakeId itemId = SnowflakeId.of(6001L);
    SprintBacklogItem item =
        SprintBacklogItem.builder()
            .id(itemId)
            .sprintId(SnowflakeId.of(1001L))
            .backlogItemId(SnowflakeId.of(7001L))
            .workDescription("ログイン画面を実装する")
            .status(TaskStatus.DONE)
            .assigneeId(SnowflakeId.of(8001L))
            .version(1L)
            .createdAt(LocalDateTime.of(2026, 12, 1, 9, 0))
            .updatedAt(LocalDateTime.of(2026, 12, 10, 10, 0))
            .build();
    when(confirmIncrementCommandService.execute(any())).thenReturn(itemId);
    when(sprintBacklogItemQueryService.findById(itemId)).thenReturn(Optional.of(item));
  }

  private static String bodyWithNotes(String notes) {
    return "{\"definitionOfDoneSatisfied\":true,\"confirmationNotes\":\""
        + notes
        + "\",\"actorEmployeeId\":\"8002\"}";
  }

  @Test
  @DisplayName("完成確認したとき、200で完了後のSprint Backlog項目を返し、入力をコマンドへ渡す（IDは文字列）")
  void shouldConfirmIncrement() throws Exception {
    givenConfirmed();

    MvcResult result = post("1001", "6001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"6001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"backlogItemId\":\"7001\"")
        .contains("\"status\":\"DONE\"");
    ConfirmIncrementCommand command = capturedCommand();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getSprintBacklogItemId()).isEqualTo(SnowflakeId.of(6001L));
    assertThat(command.getDefinitionOfDoneSatisfied()).isTrue();
    assertThat(command.getConfirmationNotes()).isEqualTo("受入テスト済み");
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("完成の定義を満たさない申告のとき、falseのままコマンドへ渡す")
  void shouldPassUnsatisfiedDefinitionOfDone() throws Exception {
    givenConfirmed();

    post(
        "1001",
        "6001",
        "{\"definitionOfDoneSatisfied\":false,\"actorEmployeeId\":\"8002\"}");

    assertThat(capturedCommand().getDefinitionOfDoneSatisfied()).isFalse();
  }

  @Test
  @DisplayName("備考を省略したとき、備考はnullでコマンドへ渡す")
  void shouldPassNullNotesWhenOmitted() throws Exception {
    givenConfirmed();

    MvcResult result =
        post("1001", "6001", "{\"definitionOfDoneSatisfied\":true,\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedCommand().getConfirmationNotes()).isNull();
  }

  @Test
  @DisplayName("備考が最大文字数ちょうどのとき、200で完成確認できる")
  void shouldAcceptNotesAtMaxLength() throws Exception {
    givenConfirmed();
    String notes = "a".repeat(IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH);

    MvcResult result = post("1001", "6001", bodyWithNotes(notes));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedCommand().getConfirmationNotes()).isEqualTo(notes);
  }

  @Test
  @DisplayName("備考が最大文字数を超えるとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenNotesTooLong() throws Exception {
    String notes = "a".repeat(IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH + 1);

    MvcResult result = post("1001", "6001", bodyWithNotes(notes));

    assertProblem(result, 400);
    verifyNoInteractions(confirmIncrementCommandService);
  }

  @Test
  @DisplayName("完成の定義の充足が未指定のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenDefinitionOfDoneMissing() throws Exception {
    MvcResult result = post("1001", "6001", "{\"actorEmployeeId\":\"8002\"}");

    assertProblem(result, 400);
    verifyNoInteractions(confirmIncrementCommandService);
  }

  @Test
  @DisplayName("確認者が未指定または空のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenActorMissing() throws Exception {
    assertProblem(post("1001", "6001", "{\"definitionOfDoneSatisfied\":true}"), 400);
    assertProblem(
        post(
            "1001",
            "6001",
            "{\"definitionOfDoneSatisfied\":true,\"actorEmployeeId\":\" \"}"),
        400);
    verifyNoInteractions(confirmIncrementCommandService);
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(post("abc", "6001", VALID_BODY), 400);
    assertProblem(post("1001", "abc", VALID_BODY), 400);
    assertProblem(
        post(
            "1001",
            "6001",
            "{\"definitionOfDoneSatisfied\":true,\"actorEmployeeId\":\"abc\"}"),
        400);
    verifyNoInteractions(confirmIncrementCommandService);
  }

  @Test
  @DisplayName("本文を読み取れないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenBodyMalformed() throws Exception {
    assertProblem(post("1001", "6001", "{not json"), 400);
    assertProblem(
        post(
            "1001",
            "6001",
            "{\"definitionOfDoneSatisfied\":\"maybe\",\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(confirmIncrementCommandService);
  }

  @Test
  @DisplayName("スプリントまたはSprint Backlog項目が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(confirmIncrementCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Backlog item not found: 6001"));

    MvcResult result = post("1001", "6001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString())
        .contains("Sprint Backlog item not found: 6001");
  }

  @Test
  @DisplayName("完成の定義を満たさない、または完了にできない状態のとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenNotConfirmable() throws Exception {
    when(confirmIncrementCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Definition of Done is not satisfied"));

    assertProblem(post("1001", "6001", VALID_BODY), 409);
  }

  @Test
  @DisplayName("同時更新で楽観ロックに失敗したとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnOptimisticLockingFailure() throws Exception {
    when(confirmIncrementCommandService.execute(any()))
        .thenThrow(new OptimisticLockingFailureException("version mismatch"));

    assertProblem(post("1001", "6001", VALID_BODY), 409);
  }
}
