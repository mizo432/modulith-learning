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
import undecided.agiloom.sprintExecution.internal.command.SetSprintGoalCommand;
import undecided.agiloom.sprintExecution.internal.command.SetSprintGoalCommandService;
import undecided.agiloom.sprintExecution.internal.command.UpdateSprintGoalCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateSprintGoalCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintGoalQueryService;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintGoalCommandControllerのテスト（UC-SP-004 設定、UC-SP-005 更新）")
class SprintGoalCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"goalDescription":"ログイン機能を完成させる","relatedItems":"PBI-1, PBI-2"}
      """;

  @Mock private SetSprintGoalCommandService setSprintGoalCommandService;
  @Mock private UpdateSprintGoalCommandService updateSprintGoalCommandService;
  @Mock private SprintGoalQueryService sprintGoalQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    SprintGoalCommandController controller =
        new SprintGoalCommandController(
            setSprintGoalCommandService, updateSprintGoalCommandService, sprintGoalQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintGoalExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/goal")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/sprints/" + sprintId + "/goal")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  @Test
  @DisplayName("Sprint Goalを設定したとき、200で設定したSprint Goalを返す（IDは文字列）")
  void shouldSetSprintGoal() throws Exception {
    SnowflakeId goalId = SnowflakeId.of(5001L);
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    SprintGoal goal =
        SprintGoal.builder()
            .id(goalId)
            .sprintId(SnowflakeId.of(1001L))
            .goalDescription("ログイン機能を完成させる")
            .relatedItems("PBI-1, PBI-2")
            .createdAt(now)
            .updatedAt(now)
            .build();
    when(setSprintGoalCommandService.execute(any())).thenReturn(goalId);
    when(sprintGoalQueryService.findById(goalId)).thenReturn(Optional.of(goal));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"5001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"goalDescription\":\"ログイン機能を完成させる\"")
        .contains("\"relatedItems\":\"PBI-1, PBI-2\"");
    ArgumentCaptor<SetSprintGoalCommand> captor =
        ArgumentCaptor.forClass(SetSprintGoalCommand.class);
    verify(setSprintGoalCommandService).execute(captor.capture());
    assertThat(captor.getValue().getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(captor.getValue().getGoalDescription()).isEqualTo("ログイン機能を完成させる");
    assertThat(captor.getValue().getRelatedItems()).isEqualTo("PBI-1, PBI-2");
  }

  @Test
  @DisplayName("目的が空のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenGoalDescriptionBlank() throws Exception {
    MvcResult result = post("1001", "{\"goalDescription\":\"\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    verifyNoInteractions(setSprintGoalCommandService);
  }

  @Test
  @DisplayName("目的が最大文字数を超えるとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestWhenGoalDescriptionTooLong() throws Exception {
    String tooLong = "あ".repeat(SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH + 1);

    MvcResult result = post("1001", "{\"goalDescription\":\"" + tooLong + "\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(setSprintGoalCommandService);
  }

  @Test
  @DisplayName("スプリントIDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenSprintIdInvalid() throws Exception {
    MvcResult result = post("abc", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    verifyNoInteractions(setSprintGoalCommandService);
  }

  @Test
  @DisplayName("コマンドがIllegalArgumentExceptionを投げたとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnIllegalArgument() throws Exception {
    when(setSprintGoalCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("relatedItems must not be blank"));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString())
        .contains("relatedItems must not be blank");
  }

  @Test
  @DisplayName("スプリントが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenSprintMissing() throws Exception {
    when(setSprintGoalCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("Sprint Goalが設定済みのとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenAlreadySet() throws Exception {
    when(setSprintGoalCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Sprint Goal is already set for sprint: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("Sprint Goalを更新したとき、200で更新後のSprint Goalを返す（IDは文字列）")
  void shouldUpdateSprintGoal() throws Exception {
    SnowflakeId goalId = SnowflakeId.of(5001L);
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 9, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 12, 9, 10, 0);
    SprintGoal goal =
        SprintGoal.builder()
            .id(goalId)
            .sprintId(SnowflakeId.of(1001L))
            .goalDescription("決済機能を完成させる")
            .relatedItems("PBI-3")
            .createdAt(createdAt)
            .updatedAt(updatedAt)
            .build();
    when(updateSprintGoalCommandService.execute(any())).thenReturn(goalId);
    when(sprintGoalQueryService.findById(goalId)).thenReturn(Optional.of(goal));

    MvcResult result =
        put("1001", "{\"goalDescription\":\"決済機能を完成させる\",\"relatedItems\":\"PBI-3\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"5001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"goalDescription\":\"決済機能を完成させる\"")
        .contains("\"relatedItems\":\"PBI-3\"");
    ArgumentCaptor<UpdateSprintGoalCommand> captor =
        ArgumentCaptor.forClass(UpdateSprintGoalCommand.class);
    verify(updateSprintGoalCommandService).execute(captor.capture());
    assertThat(captor.getValue().getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(captor.getValue().getGoalDescription()).isEqualTo("決済機能を完成させる");
    assertThat(captor.getValue().getRelatedItems()).isEqualTo("PBI-3");
    verifyNoInteractions(setSprintGoalCommandService);
  }

  @Test
  @DisplayName("更新で関連項目を省略したとき、関連項目なし（null）でコマンドを実行する")
  void shouldPassNullRelatedItemsOnUpdate() throws Exception {
    SnowflakeId goalId = SnowflakeId.of(5001L);
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    SprintGoal goal =
        SprintGoal.builder()
            .id(goalId)
            .sprintId(SnowflakeId.of(1001L))
            .goalDescription("目的")
            .createdAt(now)
            .updatedAt(now)
            .build();
    when(updateSprintGoalCommandService.execute(any())).thenReturn(goalId);
    when(sprintGoalQueryService.findById(goalId)).thenReturn(Optional.of(goal));

    MvcResult result = put("1001", "{\"goalDescription\":\"目的\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    ArgumentCaptor<UpdateSprintGoalCommand> captor =
        ArgumentCaptor.forClass(UpdateSprintGoalCommand.class);
    verify(updateSprintGoalCommandService).execute(captor.capture());
    assertThat(captor.getValue().getRelatedItems()).isNull();
  }

  @Test
  @DisplayName("更新で目的が空のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestOnUpdateWhenGoalDescriptionBlank() throws Exception {
    MvcResult result = put("1001", "{\"goalDescription\":\" \"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString()).contains("goalDescription");
    verifyNoInteractions(updateSprintGoalCommandService);
  }

  @Test
  @DisplayName("更新で目的が最大文字数を超えるとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestOnUpdateWhenGoalDescriptionTooLong() throws Exception {
    String tooLong = "あ".repeat(SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH + 1);

    MvcResult result = put("1001", "{\"goalDescription\":\"" + tooLong + "\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    verifyNoInteractions(updateSprintGoalCommandService);
  }

  @Test
  @DisplayName("更新で関連項目が最大文字数を超えるとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestOnUpdateWhenRelatedItemsTooLong() throws Exception {
    String tooLong = "a".repeat(SprintGoal.RELATED_ITEMS_MAX_LENGTH + 1);

    MvcResult result =
        put("1001", "{\"goalDescription\":\"目的\",\"relatedItems\":\"" + tooLong + "\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(updateSprintGoalCommandService);
  }

  @Test
  @DisplayName("更新でスプリントIDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnUpdateWhenSprintIdInvalid() throws Exception {
    MvcResult result = put("abc", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    verifyNoInteractions(updateSprintGoalCommandService);
  }

  @Test
  @DisplayName("更新対象のSprint Goalが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundOnUpdateWhenGoalMissing() throws Exception {
    when(updateSprintGoalCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Goal not found for sprint: 1001"));

    MvcResult result = put("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString())
        .contains("Sprint Goal not found for sprint: 1001");
  }

  @Test
  @DisplayName("更新が他の更新と競合したとき（楽観ロック失敗）、409のProblem Detailsを返す")
  void shouldReturnConflictOnUpdateWhenOptimisticLockFails() throws Exception {
    when(updateSprintGoalCommandService.execute(any()))
        .thenThrow(new OptimisticLockingFailureException("Sprint Goal was updated concurrently"));

    MvcResult result = put("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }
}
