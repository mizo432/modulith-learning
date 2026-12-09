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
import undecided.agiloom.sprintExecution.internal.command.MoveSprintBacklogItemCommand;
import undecided.agiloom.sprintExecution.internal.command.MoveSprintBacklogItemCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintBacklogItemQueryService;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintBoardCommandControllerのテスト（UC-SP-008 ボードを更新する）")
class SprintBoardCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"status":"IN_PROGRESS","actorEmployeeId":"8002"}
      """;

  @Mock private MoveSprintBacklogItemCommandService moveSprintBacklogItemCommandService;
  @Mock private SprintBacklogItemQueryService sprintBacklogItemQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    SprintBoardCommandController controller =
        new SprintBoardCommandController(
            moveSprintBacklogItemCommandService, sprintBacklogItemQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private MvcResult patch(String sprintId, String itemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.patch(
                    "/api/v1/sprints/" + sprintId + "/backlog-items/" + itemId + "/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("状態を移動したとき、200で移動後のSprint Backlog項目を返す（IDは文字列）")
  void shouldMoveSprintBacklogItem() throws Exception {
    SnowflakeId itemId = SnowflakeId.of(6001L);
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 9, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 12, 9, 10, 0);
    SprintBacklogItem item =
        SprintBacklogItem.builder()
            .id(itemId)
            .sprintId(SnowflakeId.of(1001L))
            .backlogItemId(SnowflakeId.of(7001L))
            .workDescription("ログイン画面を実装する")
            .status(TaskStatus.IN_PROGRESS)
            .assigneeId(SnowflakeId.of(8001L))
            .version(1L)
            .createdAt(createdAt)
            .updatedAt(updatedAt)
            .build();
    when(moveSprintBacklogItemCommandService.execute(any())).thenReturn(itemId);
    when(sprintBacklogItemQueryService.findById(itemId)).thenReturn(Optional.of(item));

    MvcResult result = patch("1001", "6001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"6001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"backlogItemId\":\"7001\"")
        .contains("\"assigneeId\":\"8001\"")
        .contains("\"status\":\"IN_PROGRESS\"")
        .contains("\"workDescription\":\"ログイン画面を実装する\"");
    ArgumentCaptor<MoveSprintBacklogItemCommand> captor =
        ArgumentCaptor.forClass(MoveSprintBacklogItemCommand.class);
    verify(moveSprintBacklogItemCommandService).execute(captor.capture());
    assertThat(captor.getValue().getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(captor.getValue().getSprintBacklogItemId()).isEqualTo(itemId);
    assertThat(captor.getValue().getTargetStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(captor.getValue().getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("担当者が未設定の項目を返すとき、assigneeIdはnullになる")
  void shouldReturnNullAssignee() throws Exception {
    SnowflakeId itemId = SnowflakeId.of(6001L);
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    SprintBacklogItem item =
        SprintBacklogItem.builder()
            .id(itemId)
            .sprintId(SnowflakeId.of(1001L))
            .backlogItemId(SnowflakeId.of(7001L))
            .status(TaskStatus.DONE)
            .createdAt(now)
            .updatedAt(now)
            .build();
    when(moveSprintBacklogItemCommandService.execute(any())).thenReturn(itemId);
    when(sprintBacklogItemQueryService.findById(itemId)).thenReturn(Optional.of(item));

    MvcResult result = patch("1001", "6001", "{\"status\":\"DONE\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).contains("\"assigneeId\":null");
  }

  @Test
  @DisplayName("状態が未指定のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenStatusMissing() throws Exception {
    MvcResult result = patch("1001", "6001", "{\"actorEmployeeId\":\"8002\"}");

    assertProblem(result, 400);
    verifyNoInteractions(moveSprintBacklogItemCommandService);
  }

  @Test
  @DisplayName("操作者が未指定のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenActorMissing() throws Exception {
    MvcResult result = patch("1001", "6001", "{\"status\":\"DONE\"}");

    assertProblem(result, 400);
    verifyNoInteractions(moveSprintBacklogItemCommandService);
  }

  @Test
  @DisplayName("定義されていない状態値のとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenStatusUnknown() throws Exception {
    MvcResult result =
        patch("1001", "6001", "{\"status\":\"BLOCKED\",\"actorEmployeeId\":\"8002\"}");

    assertProblem(result, 400);
    verifyNoInteractions(moveSprintBacklogItemCommandService);
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(patch("abc", "6001", VALID_BODY), 400);
    assertProblem(patch("1001", "abc", VALID_BODY), 400);
    assertProblem(
        patch("1001", "6001", "{\"status\":\"DONE\",\"actorEmployeeId\":\"abc\"}"), 400);
    verifyNoInteractions(moveSprintBacklogItemCommandService);
  }

  @Test
  @DisplayName("スプリントまたはSprint Backlog項目が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(moveSprintBacklogItemCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Backlog item not found: 6001"));

    MvcResult result = patch("1001", "6001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString())
        .contains("Sprint Backlog item not found: 6001");
  }

  @Test
  @DisplayName("無効な状態遷移のとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnInvalidTransition() throws Exception {
    when(moveSprintBacklogItemCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Invalid status transition: DONE -> IN_PROGRESS"));

    MvcResult result = patch("1001", "6001", VALID_BODY);

    assertProblem(result, 409);
    assertThat(result.getResponse().getContentAsString())
        .contains("Invalid status transition: DONE -> IN_PROGRESS");
  }

  @Test
  @DisplayName("同時更新で楽観ロックに失敗したとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnOptimisticLockingFailure() throws Exception {
    when(moveSprintBacklogItemCommandService.execute(any()))
        .thenThrow(new OptimisticLockingFailureException("version mismatch"));

    assertProblem(patch("1001", "6001", VALID_BODY), 409);
  }
}
