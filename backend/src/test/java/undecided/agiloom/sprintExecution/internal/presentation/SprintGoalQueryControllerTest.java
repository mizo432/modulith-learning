package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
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
import undecided.agiloom.sprintExecution.internal.query.SprintGoalQueryService;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintGoalQueryControllerのテスト（UC-SR-001 基本フロー3 Sprint Goalを確認する）")
class SprintGoalQueryControllerTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);

  @Mock private SprintGoalQueryService sprintGoalQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new SprintGoalQueryController(sprintGoalQueryService))
            .setControllerAdvice(new SprintGoalExceptionHandler())
            .build();
  }

  private MvcResult get(String sprintId) throws Exception {
    return mockMvc
        .perform(MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId + "/goal"))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("Sprint Goalが設定済みのとき、200でSprint Goalを返す（IDは文字列）")
  void shouldReturnSprintGoal() throws Exception {
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    SprintGoal goal =
        SprintGoal.builder()
            .id(SnowflakeId.of(5001L))
            .sprintId(SPRINT_ID)
            .goalDescription("ログイン機能を完成させる")
            .relatedItems("PBI-1, PBI-2")
            .createdAt(now)
            .updatedAt(now)
            .build();
    when(sprintGoalQueryService.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(goal));

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"5001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"goalDescription\":\"ログイン機能を完成させる\"")
        .contains("\"relatedItems\":\"PBI-1, PBI-2\"");
  }

  @Test
  @DisplayName("Sprint Goalが未設定のとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenGoalMissing() throws Exception {
    when(sprintGoalQueryService.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    MvcResult result = get("1001");

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("Sprint IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    MvcResult result = get("abc");

    assertProblem(result, 400);
    verifyNoInteractions(sprintGoalQueryService);
  }
}
