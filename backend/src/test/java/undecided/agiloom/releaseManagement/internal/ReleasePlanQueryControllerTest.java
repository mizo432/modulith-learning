package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleasePlanQueryControllerのテスト（UC-AD-001 作成した計画の照会・UC-AD-003 リリースを参照する）")
class ReleasePlanQueryControllerTest {

  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);

  @Mock private ReleasePlanQueryService releasePlanQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new ReleasePlanQueryController(releasePlanQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  private MvcResult get(String releasePlanId) throws Exception {
    return mockMvc
        .perform(MockMvcRequestBuilders.get("/api/v1/release-plans/" + releasePlanId))
        .andReturn();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("計画があるとき、200でリリース計画を返す（IDは文字列）")
  void shouldReturnReleasePlan() throws Exception {
    ReleasePlan plan =
        ReleasePlan.plan(
            RELEASE_PLAN_ID,
            SnowflakeId.of(1001L),
            "2027年1月リリース",
            "1.2.0",
            LocalDate.of(2027, 1, 15),
            null,
            SnowflakeId.of(8001L),
            LocalDateTime.of(2026, 12, 13, 10, 30));
    when(releasePlanQueryService.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(plan));

    MvcResult result = get("9001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9001");
    assertThat(JsonPath.<Object>read(json, "$.productId")).isEqualTo("1001");
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo("2027年1月リリース");
    assertThat(JsonPath.<Object>read(json, "$.targetVersion")).isEqualTo("1.2.0");
    assertThat(JsonPath.<Object>read(json, "$.plannedDate")).isEqualTo("2027-01-15");
    assertThat(JsonPath.<Object>read(json, "$.dependencies")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("PLANNED");
  }

  @Test
  @DisplayName("計画がないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenMissing() throws Exception {
    when(releasePlanQueryService.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    MvcResult result = get("9001");

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenIdNotNumeric() throws Exception {
    MvcResult result = get("abc");

    assertProblem(result, 400);
    verifyNoInteractions(releasePlanQueryService);
  }

  // ---- 一覧（UC-AD-003 基本フロー2） ----

  private MvcResult list() throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/release-plans")).andReturn();
  }

  @Test
  @DisplayName("一覧は、操作者を指定しなくても200で計画をサービスが返した順のまま返し、各要素は計画の内容と状態を持つ（IDは文字列）")
  void shouldListReleasePlans() throws Exception {
    // サービスが返す順と ID の大小を逆にし、コントローラが並べ替えないことを確かめる
    ReleasePlan newer =
        ReleasePlan.plan(
            SnowflakeId.of(9001L),
            SnowflakeId.of(1001L),
            "2027年2月リリース",
            "1.3.0",
            LocalDate.of(2027, 2, 20),
            "認証基盤 2.0 のリリース後に実施する",
            SnowflakeId.of(8001L),
            LocalDateTime.of(2026, 12, 13, 10, 30));
    ReleasePlan older =
        ReleasePlan.plan(
            SnowflakeId.of(9002L),
            SnowflakeId.of(1002L),
            "2027年1月リリース",
            "1.2.0",
            LocalDate.of(2027, 1, 15),
            null,
            SnowflakeId.of(8002L),
            LocalDateTime.of(2026, 12, 1, 9, 0));
    when(releasePlanQueryService.findAll()).thenReturn(List.of(newer, older));

    MvcResult result = list();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$[*].id")).containsExactly("9001", "9002");
    assertThat(JsonPath.<Object>read(json, "$[0].productId")).isEqualTo("1001");
    assertThat(JsonPath.<Object>read(json, "$[0].name")).isEqualTo("2027年2月リリース");
    assertThat(JsonPath.<Object>read(json, "$[0].targetVersion")).isEqualTo("1.3.0");
    assertThat(JsonPath.<Object>read(json, "$[0].plannedDate")).isEqualTo("2027-02-20");
    assertThat(JsonPath.<Object>read(json, "$[0].dependencies"))
        .isEqualTo("認証基盤 2.0 のリリース後に実施する");
    assertThat(JsonPath.<Object>read(json, "$[0].status")).isEqualTo("PLANNED");
    assertThat(JsonPath.<Object>read(json, "$[0].createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$[0].createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$[0].updatedAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$[1].productId")).isEqualTo("1002");
    assertThat(JsonPath.<Object>read(json, "$[1].name")).isEqualTo("2027年1月リリース");
    assertThat(JsonPath.<Object>read(json, "$[1].dependencies")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].status")).isEqualTo("PLANNED");
    assertThat(JsonPath.<Object>read(json, "$[1].createdBy")).isEqualTo("8002");
  }

  @Test
  @DisplayName("計画が1件もないとき、一覧は200で空の配列を返す")
  void shouldReturnEmptyListWhenNoPlans() throws Exception {
    when(releasePlanQueryService.findAll()).thenReturn(List.of());

    MvcResult result = list();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }
}
