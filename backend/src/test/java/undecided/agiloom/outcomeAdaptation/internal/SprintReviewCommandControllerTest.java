package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintReviewCommandControllerのテスト（UC-SR-001 Sprint Reviewを開始する）")
class SprintReviewCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"actorEmployeeId":"8001"}
      """;

  @Mock private StartSprintReviewCommandService startSprintReviewCommandService;
  @Mock private SprintReviewQueryService sprintReviewQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    SprintReviewCommandController controller =
        new SprintReviewCommandController(
            startSprintReviewCommandService, sprintReviewQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintReviewExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/sprint-review")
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
  @DisplayName("開始したとき、200で準備中のSprint Reviewを返す（IDは文字列）")
  void shouldStartSprintReview() throws Exception {
    SnowflakeId reviewId = SnowflakeId.of(7001L);
    SprintReview review =
        SprintReview.start(
            reviewId,
            SnowflakeId.of(1001L),
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    when(startSprintReviewCommandService.execute(any())).thenReturn(reviewId);
    when(sprintReviewQueryService.findById(reviewId)).thenReturn(Optional.of(review));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"7001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"status\":\"PREPARING\"")
        .contains("\"reviewDate\":\"2026-12-10\"");
    ArgumentCaptor<StartSprintReviewCommand> captor =
        ArgumentCaptor.forClass(StartSprintReviewCommand.class);
    verify(startSprintReviewCommandService).execute(captor.capture());
    assertThat(captor.getValue().sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(captor.getValue().actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
  }

  @Test
  @DisplayName("操作者IDが無いとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenActorMissing() throws Exception {
    MvcResult result = post("1001", "{}");

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString()).contains("actorEmployeeId");
    verifyNoInteractions(startSprintReviewCommandService);
  }

  @Test
  @DisplayName("操作者IDが空白のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenActorBlank() throws Exception {
    MvcResult result = post("1001", "{\"actorEmployeeId\":\" \"}");

    assertProblem(result, 400);
    verifyNoInteractions(startSprintReviewCommandService);
  }

  @Test
  @DisplayName("操作者IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenActorNotNumeric() throws Exception {
    MvcResult result = post("1001", "{\"actorEmployeeId\":\"abc\"}");

    assertProblem(result, 400);
    verifyNoInteractions(startSprintReviewCommandService);
  }

  @Test
  @DisplayName("Sprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    MvcResult result = post("abc", VALID_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(startSprintReviewCommandService);
  }

  @Test
  @DisplayName("対象Sprintが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenSprintMissing() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("操作者がPO/SMでないとき、403のProblem Detailsを返す（UC-SR-001 制約3）")
  void shouldReturnForbiddenWhenNotPoOrSm() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only PO or SM can start"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("Sprintが終了していない・開始済みのとき、409のProblem Detailsを返す（UC-SR-001 制約1・2）")
  void shouldReturnConflictOnIllegalState() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Sprint Review is already started for sprint: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 409);
  }

  @Test
  @DisplayName("同時の開始でDBの一意制約に違反したとき、409のProblem Detailsを返す（UC-SR-001 制約2）")
  void shouldReturnConflictOnUniqueViolation() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new DataIntegrityViolationException("uk_sprint_reviews_sprint"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 409);
  }
}
