package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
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
import undecided.agiloom.sprintExecution.internal.query.SprintBacklogItemQueryService;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintBacklogItemQueryControllerのテスト（UC-SR-001 基本フロー3・4 計画内容と完了・未完了を確認する）")
class SprintBacklogItemQueryControllerTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);

  @Mock private SprintBacklogItemQueryService sprintBacklogItemQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new SprintBacklogItemQueryController(sprintBacklogItemQueryService))
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private MvcResult get(String sprintId) throws Exception {
    return mockMvc
        .perform(MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId + "/backlog-items"))
        .andReturn();
  }

  private static SprintBacklogItem item(long id, TaskStatus status) {
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    return SprintBacklogItem.create(
        SnowflakeId.of(id),
        SPRINT_ID,
        SnowflakeId.of(id + 100L),
        "作業" + id,
        status,
        null,
        now,
        now,
        null);
  }

  @Test
  @DisplayName("Sprint Backlog項目一覧を取得したとき、200で完了・未完了が分かる状態付きの一覧を返す（IDは文字列）")
  void shouldListBacklogItemsWithStatus() throws Exception {
    when(sprintBacklogItemQueryService.findAllBySprintId(SPRINT_ID))
        .thenReturn(List.of(item(6001L, TaskStatus.DONE), item(6002L, TaskStatus.TODO)));

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String body = result.getResponse().getContentAsString();
    assertThat(body)
        .startsWith("[")
        .contains("\"id\":\"6001\"")
        .contains("\"id\":\"6002\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"backlogItemId\":\"6101\"")
        .contains("\"status\":\"DONE\"")
        .contains("\"status\":\"TODO\"");
  }

  @Test
  @DisplayName("Sprint Backlog項目が無いとき、200で空の一覧を返す")
  void shouldReturnEmptyList() throws Exception {
    when(sprintBacklogItemQueryService.findAllBySprintId(SPRINT_ID)).thenReturn(List.of());

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).isEqualTo("[]");
  }

  @Test
  @DisplayName("Sprintが存在しない（論理削除済みを含む）とき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenSprintMissing() throws Exception {
    when(sprintBacklogItemQueryService.findAllBySprintId(SPRINT_ID))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("Sprint IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    MvcResult result = get("abc");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    verifyNoInteractions(sprintBacklogItemQueryService);
  }
}
