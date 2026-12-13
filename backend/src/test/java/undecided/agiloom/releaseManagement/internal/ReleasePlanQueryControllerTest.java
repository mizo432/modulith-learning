package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleasePlanQueryControllerのテスト（UC-AD-001 作成した計画の照会）")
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
}
