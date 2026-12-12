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
import undecided.agiloom.sprintExecution.internal.command.LinkTaskUserStoryCommand;
import undecided.agiloom.sprintExecution.internal.command.TaskUserStoryLinkCommandService;
import undecided.agiloom.sprintExecution.internal.command.UnlinkTaskUserStoryCommand;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * UC-SP-023 の HTTP 契約のテスト。例外ハンドラは本番と同じ {@link SprintBoardExceptionHandler} を使い、その
 * assignableTypes に新しいコントローラが登録されていない場合は Problem Details にならないことで検出する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskUserStoryLinkCommandControllerのテスト（UC-SP-023 タスクとUser Storyの関連を設定・解除する）")
class TaskUserStoryLinkCommandControllerTest {

  private static final String VALID_LINK_BODY =
      """
      {"backlogItemId":"5001","actorEmployeeId":"8002"}
      """;

  private static final String VALID_UNLINK_BODY =
      """
      {"actorEmployeeId":"8002"}
      """;

  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 12, 15, 30);

  @Mock private TaskUserStoryLinkCommandService taskUserStoryLinkCommandService;
  @Mock private TaskQueryService taskQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    TaskUserStoryLinkCommandController controller =
        new TaskUserStoryLinkCommandController(taskUserStoryLinkCommandService, taskQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private static String path(String sprintId, String taskId) {
    return "/api/v1/sprints/" + sprintId + "/tasks/" + taskId + "/user-story";
  }

  private MvcResult put(String sprintId, String taskId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put(path(sprintId, taskId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult delete(String sprintId, String taskId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.delete(path(sprintId, taskId))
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

  private static Task task() {
    return Task.registerUrgent(TASK_ID, SnowflakeId.of(1001L), "本番障害の対応", null, CREATED_AT);
  }

  private LinkTaskUserStoryCommand capturedLinkCommand() {
    ArgumentCaptor<LinkTaskUserStoryCommand> captor =
        ArgumentCaptor.forClass(LinkTaskUserStoryCommand.class);
    verify(taskUserStoryLinkCommandService).link(captor.capture());
    return captor.getValue();
  }

  private UnlinkTaskUserStoryCommand capturedUnlinkCommand() {
    ArgumentCaptor<UnlinkTaskUserStoryCommand> captor =
        ArgumentCaptor.forClass(UnlinkTaskUserStoryCommand.class);
    verify(taskUserStoryLinkCommandService).unlink(captor.capture());
    return captor.getValue();
  }

  // ==== PUT（関連の設定） ====

  @Test
  @DisplayName("関連を設定したとき、200で関連後のタスク（タスクID・スプリントID・User Story IDは文字列）を返し、IDを変換したコマンドを実行する")
  void shouldLinkUserStory() throws Exception {
    Task task = task();
    task.linkUserStory(SnowflakeId.of(5001L), UPDATED_AT);
    when(taskUserStoryLinkCommandService.link(any())).thenReturn(TASK_ID);
    when(taskQueryService.findById(TASK_ID)).thenReturn(Optional.of(task));

    MvcResult result = put("1001", "7001", VALID_LINK_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"taskId\":\"7001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"backlogItemId\":\"5001\"");
    LinkTaskUserStoryCommand command = capturedLinkCommand();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getTaskId()).isEqualTo(TASK_ID);
    assertThat(command.getBacklogItemId()).isEqualTo(SnowflakeId.of(5001L));
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("User Story ID・操作者が未入力または空白のとき、設定は400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenLinkRequiredMissing() throws Exception {
    assertProblem(put("1001", "7001", "{\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(put("1001", "7001", "{\"backlogItemId\":\"\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(put("1001", "7001", "{\"backlogItemId\":\" \",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(put("1001", "7001", "{\"backlogItemId\":\"5001\"}"), 400);
    assertProblem(put("1001", "7001", "{\"backlogItemId\":\"5001\",\"actorEmployeeId\":\" \"}"), 400);
    verifyNoInteractions(taskUserStoryLinkCommandService);
  }

  @Test
  @DisplayName("スプリントID・タスクID・User Story ID・操作者IDのいずれかが数値でないとき、設定は400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenLinkIdInvalid() throws Exception {
    assertProblem(put("abc", "7001", VALID_LINK_BODY), 400);
    assertProblem(put("1001", "xyz", VALID_LINK_BODY), 400);
    assertProblem(put("1001", "7001", "{\"backlogItemId\":\"s1\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(put("1001", "7001", "{\"backlogItemId\":\"5001\",\"actorEmployeeId\":\"x\"}"), 400);
    verifyNoInteractions(taskUserStoryLinkCommandService);
  }

  @Test
  @DisplayName("本文が読み取れないとき、設定は400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenLinkBodyMalformed() throws Exception {
    assertProblem(put("1001", "7001", "{"), 400);
    verifyNoInteractions(taskUserStoryLinkCommandService);
  }

  @Test
  @DisplayName("タスク・スプリント・User Storyが存在しないとき、設定は404のProblem Detailsを返す")
  void shouldReturnNotFoundOnLink() throws Exception {
    when(taskUserStoryLinkCommandService.link(any()))
        .thenThrow(new EntityNotFoundException("Task not found: 7001"));

    MvcResult result = put("1001", "7001", VALID_LINK_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("\"title\":\"Not Found\"");
  }

  @Test
  @DisplayName("同じUser Storyに関連済みなど状態が整合しないとき、設定は409のProblem Detailsを返す")
  void shouldReturnConflictOnLink() throws Exception {
    when(taskUserStoryLinkCommandService.link(any()))
        .thenThrow(new IllegalStateException("Task is already linked to the user story"));

    MvcResult result = put("1001", "7001", VALID_LINK_BODY);

    assertProblem(result, 409);
    assertThat(result.getResponse().getContentAsString()).contains("\"title\":\"Conflict\"");
  }

  @Test
  @DisplayName("同時更新（楽観ロックの失敗）のとき、設定は409のProblem Detailsを返す")
  void shouldReturnConflictOnLinkOptimisticLockFailure() throws Exception {
    when(taskUserStoryLinkCommandService.link(any()))
        .thenThrow(new OptimisticLockingFailureException("version mismatch"));

    assertProblem(put("1001", "7001", VALID_LINK_BODY), 409);
  }

  @Test
  @DisplayName("サービスが入力不正と判定したとき、設定は400のProblem Detailsを返す")
  void shouldReturnBadRequestOnLinkIllegalArgument() throws Exception {
    when(taskUserStoryLinkCommandService.link(any()))
        .thenThrow(new IllegalArgumentException("Task backlogItemId must not be null"));

    assertProblem(put("1001", "7001", VALID_LINK_BODY), 400);
  }

  // ==== DELETE（関連の解除） ====

  @Test
  @DisplayName("関連を解除したとき、200で解除後のタスク（User Story IDはnull）を返し、IDを変換したコマンドを実行する")
  void shouldUnlinkUserStory() throws Exception {
    when(taskUserStoryLinkCommandService.unlink(any())).thenReturn(TASK_ID);
    when(taskQueryService.findById(TASK_ID)).thenReturn(Optional.of(task()));

    MvcResult result = delete("1001", "7001", VALID_UNLINK_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"taskId\":\"7001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"backlogItemId\":null");
    UnlinkTaskUserStoryCommand command = capturedUnlinkCommand();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getTaskId()).isEqualTo(TASK_ID);
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("操作者が未入力または空白のとき、解除は400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenUnlinkRequiredMissing() throws Exception {
    assertProblem(delete("1001", "7001", "{}"), 400);
    assertProblem(delete("1001", "7001", "{\"actorEmployeeId\":\" \"}"), 400);
    verifyNoInteractions(taskUserStoryLinkCommandService);
  }

  @Test
  @DisplayName("スプリントID・タスクID・操作者IDのいずれかが数値でないとき、解除は400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenUnlinkIdInvalid() throws Exception {
    assertProblem(delete("abc", "7001", VALID_UNLINK_BODY), 400);
    assertProblem(delete("1001", "xyz", VALID_UNLINK_BODY), 400);
    assertProblem(delete("1001", "7001", "{\"actorEmployeeId\":\"x\"}"), 400);
    verifyNoInteractions(taskUserStoryLinkCommandService);
  }

  @Test
  @DisplayName("本文が読み取れないとき、解除は400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenUnlinkBodyMalformed() throws Exception {
    assertProblem(delete("1001", "7001", "{"), 400);
    verifyNoInteractions(taskUserStoryLinkCommandService);
  }

  @Test
  @DisplayName("タスクまたはスプリントが存在しないとき、解除は404のProblem Detailsを返す")
  void shouldReturnNotFoundOnUnlink() throws Exception {
    when(taskUserStoryLinkCommandService.unlink(any()))
        .thenThrow(new EntityNotFoundException("Task not found: 7001"));

    assertProblem(delete("1001", "7001", VALID_UNLINK_BODY), 404);
  }

  @Test
  @DisplayName("関連のないタスクを解除しようとしたとき、解除は409のProblem Detailsを返す")
  void shouldReturnConflictOnUnlink() throws Exception {
    when(taskUserStoryLinkCommandService.unlink(any()))
        .thenThrow(new IllegalStateException("Task is not linked to any user story"));

    assertProblem(delete("1001", "7001", VALID_UNLINK_BODY), 409);
  }
}
