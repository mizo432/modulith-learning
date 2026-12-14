package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 利用状況の参照系API（UC-AD-009 基本フロー5 ユーザーが内容を確認する）のテスト。
 *
 * <p>例外ハンドラ（{@link ReleasePlanExceptionHandler}）を組み込み、404・400 が RFC 9457（Problem Details）になることを確かめる。
 * 例外ハンドラは対象のコントローラーを限定しているため、新しいコントローラーが対象に含まれていなければこのテストは失敗する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UsageQueryControllerのテスト（UC-AD-009 利用状況を確認する）")
class UsageQueryControllerTest {

  private static final SnowflakeId FIRST_ID = SnowflakeId.of(9302L);
  private static final SnowflakeId SECOND_ID = SnowflakeId.of(9301L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 14, 10, 1);

  @Mock private UsageQueryService usageQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new UsageQueryController(usageQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  private static Usage reportUsage() {
    Usage usage =
        Usage.startMeasuring(
            FIRST_ID, "レポート出力", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), CREATED_AT);
    usage.complete(1234, 56, "増加", 12.5, COMPLETED_AT);
    return usage;
  }

  private static Usage searchUsage() {
    Usage usage =
        Usage.startMeasuring(
            SECOND_ID, "検索", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), CREATED_AT);
    usage.complete(null, null, null, null, COMPLETED_AT);
    return usage;
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  // ---- 一覧 ----

  @Test
  @DisplayName("一覧は、操作者を指定しなくても200で、サービスが返した利用状況をその順のまま、IDを文字列にして返す")
  void shouldListUsagesInServiceOrder() throws Exception {
    when(usageQueryService.findAll()).thenReturn(List.of(searchUsage(), reportUsage()));

    MvcResult result = get("/api/v1/usages");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        JsonPath.read(result.getResponse().getContentAsString(), "$[*]");
    assertThat(elements).extracting(element -> element.get("id")).containsExactly("9301", "9302");
    assertThat(elements)
        .extracting(element -> element.get("featureName"))
        .containsExactly("検索", "レポート出力");
    assertThat(elements.get(1).get("usageCount")).isEqualTo(1234);
    assertThat(elements.get(1).get("periodStart")).isEqualTo("2026-11-01");
    assertThat(elements.get(1).get("status")).isEqualTo("COMPLETED");
    assertThat(elements.get(0).get("usageCount")).isNull();
  }

  @Test
  @DisplayName("利用状況が1件もないとき、200で空の配列を返す")
  void shouldReturnEmptyArray() throws Exception {
    when(usageQueryService.findAll()).thenReturn(List.of());

    MvcResult result = get("/api/v1/usages");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).isEqualTo("[]");
  }

  // ---- 詳細 ----

  @Test
  @DisplayName("IDで参照すると、200でその利用状況の全属性を返す（IDは文字列）")
  void shouldReturnUsage() throws Exception {
    when(usageQueryService.getById(FIRST_ID)).thenReturn(reportUsage());

    MvcResult result = get("/api/v1/usages/9302");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9302");
    assertThat(JsonPath.<Object>read(json, "$.featureName")).isEqualTo("レポート出力");
    assertThat(JsonPath.<Object>read(json, "$.periodStart")).isEqualTo("2026-11-01");
    assertThat(JsonPath.<Object>read(json, "$.periodEnd")).isEqualTo("2026-11-30");
    assertThat(JsonPath.<Object>read(json, "$.usageCount")).isEqualTo(1234);
    assertThat(JsonPath.<Object>read(json, "$.activeUserCount")).isEqualTo(56);
    assertThat(JsonPath.<Object>read(json, "$.accessTrend")).isEqualTo("増加");
    assertThat(JsonPath.<Object>read(json, "$.averageUsageMinutes")).isEqualTo(12.5);
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("COMPLETED");
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-14T10:00:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-14T10:01:00");
  }

  @Test
  @DisplayName("存在しない利用状況のIDで参照すると、404のProblem Detailsで利用状況が見つからないことを返す")
  void shouldReturnNotFound() throws Exception {
    SnowflakeId missing = SnowflakeId.of(9399L);
    when(usageQueryService.getById(missing)).thenThrow(NotFoundExceptions.usage(missing));

    MvcResult result = get("/api/v1/usages/9399");

    assertProblem(result, 404);
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.usage(missing).getMessage());
  }

  @Test
  @DisplayName("NotFoundExceptions.usageのメッセージは、利用状況が見つからないことと対象のIDを示す")
  void notFoundMessageShouldNameUsageAndId() {
    assertThat(NotFoundExceptions.usage(SnowflakeId.of(9399L)).getMessage())
        .isEqualTo("Usage not found: 9399");
  }

  @Test
  @DisplayName("数値でない利用状況のIDで参照すると、400のProblem Detailsを返し、サービスを呼ばない")
  void shouldReturnBadRequestForNonNumericId() throws Exception {
    MvcResult result = get("/api/v1/usages/abc");

    assertProblem(result, 400);
    verifyNoInteractions(usageQueryService);
  }
}
