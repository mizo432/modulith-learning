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
import undecided.agiloom.sprintExecution.internal.query.ImpedimentQueryService;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ImpedimentQueryControllerのテスト（UC-SP-011 障害を参照する）")
class ImpedimentQueryControllerTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);

  @Mock private ImpedimentQueryService impedimentQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new ImpedimentQueryController(impedimentQueryService))
            .setControllerAdvice(new ImpedimentExceptionHandler())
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

  private static Impediment impediment(long id, String title, ImpedimentStatus status) {
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 9, 10, 0);
    return Impediment.builder()
        .id(SnowflakeId.of(id))
        .sprintId(SPRINT_ID)
        .title(title)
        .description("テストサーバーが起動しない")
        .impact("全テストが実行できない")
        .assigneeId(SnowflakeId.of(8001L))
        .status(status)
        .version(0L)
        .resolvedAt(status == ImpedimentStatus.RESOLVED ? createdAt.plusHours(2) : null)
        .createdAt(createdAt)
        .updatedAt(createdAt)
        .build();
  }

  @Test
  @DisplayName("障害一覧を取得したとき、200で一覧を順序どおり返す（IDは文字列）")
  void shouldListImpediments() throws Exception {
    when(impedimentQueryService.findAllBySprintId(SPRINT_ID))
        .thenReturn(
            List.of(
                impediment(5001L, "テスト環境がダウンしている", ImpedimentStatus.NEW),
                impediment(5002L, "レビュアーが不在", ImpedimentStatus.RESOLVED)));

    MvcResult result = get("/api/v1/sprints/1001/impediments");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String body = result.getResponse().getContentAsString();
    assertThat(body)
        .startsWith("[")
        .contains("\"id\":\"5001\"")
        .contains("\"id\":\"5002\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"assigneeId\":\"8001\"")
        .contains("\"status\":\"NEW\"")
        .contains("\"status\":\"RESOLVED\"");
    assertThat(body.indexOf("\"id\":\"5001\"")).isLessThan(body.indexOf("\"id\":\"5002\""));
  }

  @Test
  @DisplayName("障害が無いとき、200で空配列を返す")
  void shouldReturnEmptyList() throws Exception {
    when(impedimentQueryService.findAllBySprintId(SPRINT_ID)).thenReturn(List.of());

    MvcResult result = get("/api/v1/sprints/1001/impediments");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).isEqualTo("[]");
  }

  @Test
  @DisplayName("スプリントが存在しないとき、一覧取得は404のProblem Detailsを返す")
  void shouldReturn404WhenSprintNotFoundOnList() throws Exception {
    when(impedimentQueryService.findAllBySprintId(SPRINT_ID))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = get("/api/v1/sprints/1001/impediments");

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("スプリントIDが数値でないとき、一覧取得は400のProblem Detailsを返す")
  void shouldReturn400WhenSprintIdIsNotNumericOnList() throws Exception {
    MvcResult result = get("/api/v1/sprints/abc/impediments");

    assertProblem(result, 400);
    verifyNoInteractions(impedimentQueryService);
  }

  @Test
  @DisplayName("障害の詳細を取得したとき、200で全項目を返す")
  void shouldGetImpediment() throws Exception {
    when(impedimentQueryService.getBySprintIdAndId(SPRINT_ID, SnowflakeId.of(5002L)))
        .thenReturn(impediment(5002L, "レビュアーが不在", ImpedimentStatus.RESOLVED));

    MvcResult result = get("/api/v1/sprints/1001/impediments/5002");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"5002\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"title\":\"レビュアーが不在\"")
        .contains("\"description\":\"テストサーバーが起動しない\"")
        .contains("\"impact\":\"全テストが実行できない\"")
        .contains("\"assigneeId\":\"8001\"")
        .contains("\"status\":\"RESOLVED\"")
        .doesNotContain("\"resolvedAt\":null");
  }

  @Test
  @DisplayName("障害が存在しないとき、詳細取得は404のProblem Detailsを返す")
  void shouldReturn404WhenImpedimentNotFound() throws Exception {
    when(impedimentQueryService.getBySprintIdAndId(SPRINT_ID, SnowflakeId.of(5009L)))
        .thenThrow(new EntityNotFoundException("Impediment not found: 5009"));

    MvcResult result = get("/api/v1/sprints/1001/impediments/5009");

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Impediment not found: 5009");
  }

  @Test
  @DisplayName("障害IDが数値でないとき、詳細取得は400のProblem Detailsを返す")
  void shouldReturn400WhenImpedimentIdIsNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/sprints/1001/impediments/xyz");

    assertProblem(result, 400);
    verifyNoInteractions(impedimentQueryService);
  }

  @Test
  @DisplayName("スプリントIDが数値でないとき、詳細取得は400のProblem Detailsを返す")
  void shouldReturn400WhenSprintIdIsNotNumericOnDetail() throws Exception {
    MvcResult result = get("/api/v1/sprints/abc/impediments/5001");

    assertProblem(result, 400);
    verifyNoInteractions(impedimentQueryService);
  }
}
