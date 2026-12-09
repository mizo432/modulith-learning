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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.sprintExecution.internal.command.SetSprintGoalCommand;
import undecided.agiloom.sprintExecution.internal.command.SetSprintGoalCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintGoalQueryService;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintGoalCommandControllerのテスト（UC-SP-004）")
class SprintGoalCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"goalDescription":"ログイン機能を完成させる","relatedItems":"PBI-1, PBI-2"}
      """;

  @Mock private SetSprintGoalCommandService setSprintGoalCommandService;
  @Mock private SprintGoalQueryService sprintGoalQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    SprintGoalCommandController controller =
        new SprintGoalCommandController(setSprintGoalCommandService, sprintGoalQueryService);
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
}
