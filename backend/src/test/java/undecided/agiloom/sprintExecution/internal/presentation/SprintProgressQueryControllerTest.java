package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
import undecided.agiloom.sprintExecution.internal.query.SprintProgress;
import undecided.agiloom.sprintExecution.internal.query.SprintProgressQueryService;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintProgressQueryControllerのテスト（UC-SP-014 スプリント進捗を確認する）")
class SprintProgressQueryControllerTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 10, 0);

  @Mock private SprintProgressQueryService sprintProgressQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new SprintProgressQueryController(sprintProgressQueryService))
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static List<String> strings(DocumentContext json, String path) {
    return json.read(path);
  }

  private static Sprint sprint() {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3001L))
        .sprintNumber(3)
        .title("Sprint 3")
        .startDate(LocalDate.of(2026, 12, 1))
        .endDate(LocalDate.of(2026, 12, 14))
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  private static SprintBacklogItem item(long id, TaskStatus status) {
    return SprintBacklogItem.create(
        SnowflakeId.of(id),
        SPRINT_ID,
        SnowflakeId.of(4001L),
        "作業 " + id,
        status,
        SnowflakeId.of(8001L),
        NOW,
        NOW,
        null);
  }

  private static Impediment impediment(long id, ImpedimentStatus status) {
    return Impediment.create(
        SnowflakeId.of(id),
        SPRINT_ID,
        "障害 " + id,
        "阻害要因",
        null,
        null,
        status,
        null,
        NOW,
        NOW,
        null);
  }

  private static Dependency dependency(long id, long source, long target) {
    return Dependency.create(
        SnowflakeId.of(id),
        SnowflakeId.of(source),
        SnowflakeId.of(target),
        DependencyType.BLOCKS,
        null,
        NOW,
        NOW,
        null);
  }

  private static SprintProgress progress() {
    Map<TaskStatus, Long> counts = new EnumMap<>(TaskStatus.class);
    counts.put(TaskStatus.TODO, 1L);
    counts.put(TaskStatus.IN_PROGRESS, 0L);
    counts.put(TaskStatus.IN_REVIEW, 0L);
    counts.put(TaskStatus.DONE, 2L);
    return new SprintProgress(
        sprint(),
        List.of(
            item(6002L, TaskStatus.DONE),
            item(6001L, TaskStatus.TODO),
            item(6003L, TaskStatus.DONE)),
        counts,
        3L,
        2L,
        66,
        List.of(impediment(5001L, ImpedimentStatus.NEW)),
        List.of(dependency(7001L, 6001L, 6002L)));
  }

  @Test
  @DisplayName("進捗を取得したとき、200でスプリントの基本情報を返す（IDは文字列）")
  void shouldReturnSprintSummary() throws Exception {
    when(sprintProgressQueryService.getProgress(SPRINT_ID)).thenReturn(progress());

    MvcResult result = get("/api/v1/sprints/1001/progress");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
    assertThat(json.read("$.sprintId", Object.class)).isEqualTo("1001");
    assertThat(json.read("$.title", String.class)).isEqualTo("Sprint 3");
    assertThat(json.read("$.status", String.class)).isEqualTo("ACTIVE");
    assertThat(json.read("$.startDate", Object.class)).isNotNull();
    assertThat(json.read("$.endDate", Object.class)).isNotNull();
  }

  @Test
  @DisplayName("進捗を取得したとき、状態ごとの件数・総件数・完了件数・進捗率を返す")
  void shouldReturnCountsAndProgressRate() throws Exception {
    when(sprintProgressQueryService.getProgress(SPRINT_ID)).thenReturn(progress());

    MvcResult result = get("/api/v1/sprints/1001/progress");

    DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
    assertThat(json.<Map<String, Object>>read("$.statusCounts"))
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("TODO", 1, "IN_PROGRESS", 0, "IN_REVIEW", 0, "DONE", 2));
    assertThat(json.read("$.totalItemCount", Integer.class)).isEqualTo(3);
    assertThat(json.read("$.doneItemCount", Integer.class)).isEqualTo(2);
    assertThat(json.read("$.progressRate", Integer.class)).isEqualTo(66);
  }

  @Test
  @DisplayName("進捗を取得したとき、項目・リスク・依存関係をサービスの順序どおり文字列IDで返す")
  void shouldReturnItemsRisksAndDependencies() throws Exception {
    when(sprintProgressQueryService.getProgress(SPRINT_ID)).thenReturn(progress());

    MvcResult result = get("/api/v1/sprints/1001/progress");

    DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
    assertThat(strings(json, "$.items[*].id")).containsExactly("6002", "6001", "6003");
    assertThat(strings(json, "$.items[*].sprintId")).containsOnly("1001");
    assertThat(strings(json, "$.items[*].status")).containsExactly("DONE", "TODO", "DONE");
    assertThat(strings(json, "$.items[*].assigneeId")).containsOnly("8001");
    assertThat(strings(json, "$.risks[*].id")).containsExactly("5001");
    assertThat(strings(json, "$.risks[*].status")).containsExactly("NEW");
    assertThat(strings(json, "$.dependencies[*].id")).containsExactly("7001");
    assertThat(strings(json, "$.dependencies[*].sourceItemId")).containsExactly("6001");
    assertThat(strings(json, "$.dependencies[*].targetItemId")).containsExactly("6002");
    assertThat(strings(json, "$.dependencies[*].dependencyType"))
        .containsExactly("BLOCKS");
  }

  @Test
  @DisplayName("スプリントが存在しないとき、404のProblem Detailsを返す")
  void shouldReturn404WhenSprintNotFound() throws Exception {
    when(sprintProgressQueryService.getProgress(SPRINT_ID))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = get("/api/v1/sprints/1001/progress");

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("スプリントIDが数値でないとき、400のProblem Detailsを返し、サービスを呼ばない")
  void shouldReturn400WhenSprintIdIsNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/sprints/abc/progress");

    assertProblem(result, 400);
    verifyNoInteractions(sprintProgressQueryService);
  }
}
