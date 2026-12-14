package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 利用状況の参照（UC-AD-009 基本フロー5 ユーザーが内容を確認する）の統合テスト。
 *
 * <p>usages に保存した利用状況を、参照 API（一覧・詳細）から実 DB を通して確かめる。参照は ES-07 に問い合わせず、登録済みの内容を
 * そのまま返す。参照は状態を変えないため、参照の前後で行の状態・version・更新日時が変わらないことも確かめる。一覧は全件を返すため、
 * ほかのテストが残した行の影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("利用状況の参照の統合テスト（UC-AD-009）")
class ViewUsageMediumTest {

  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);
  private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 13, 10, 31);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する
  private static final SnowflakeId OLDER_WITH_LARGEST_ID = SnowflakeId.of(7_782_330L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_782_310L);
  private static final SnowflakeId NEWER_WITH_SECOND_ID = SnowflakeId.of(7_782_320L);

  private static final String FEATURE_A = "UC-AD-009 参照統合テスト用機能A";
  private static final String FEATURE_B = "UC-AD-009 参照統合テスト用機能B";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private UsageRepository usageRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  private static Usage completed(
      SnowflakeId id,
      String featureName,
      LocalDate periodStart,
      LocalDate periodEnd,
      LocalDateTime createdAt) {
    Usage usage = Usage.startMeasuring(id, featureName, periodStart, periodEnd, createdAt);
    usage.complete(1234, 56, "増加", 12.5, createdAt.plusMinutes(1));
    return usage;
  }

  /** 利用状況を保存し、参照が DB から読み直すよう永続化コンテキストを空にする。 */
  private void saveAll(Usage... usages) {
    for (Usage usage : usages) {
      usageRepository.saveAndFlush(usage);
    }
    entityManager.clear();
  }

  /** 機能名と測定期間開始で行を特定する（テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため）。 */
  private Map<String, Object> rowOf(String featureName, LocalDate periodStart) {
    return jdbcTemplate.queryForMap(
        "SELECT status, version, updated_at FROM undecided_ag.usages"
            + " WHERE feature_name = ? AND period_start = ?",
        featureName,
        periodStart);
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
  }

  /** 一覧の要素のうち、このテストで作った ID の要素だけを応答の順のまま返す。 */
  private static List<Map<String, Object>> elementsOf(MvcResult result, Set<String> ids)
      throws Exception {
    List<Map<String, Object>> elements =
        JsonPath.read(result.getResponse().getContentAsString(), "$[*]");
    return elements.stream().filter(element -> ids.contains(element.get("id"))).toList();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  // ---- 一覧 ----

  @Test
  @DisplayName("一覧は200で、利用状況を作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListNewestFirstThenByIdDescending() throws Exception {
    saveAll(
        completed(
            OLDER_WITH_LARGEST_ID,
            FEATURE_A,
            LocalDate.of(2026, 10, 1),
            LocalDate.of(2026, 10, 31),
            OLDER_AT),
        completed(
            NEWER_WITH_SMALLEST_ID,
            FEATURE_A,
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 30),
            NEWER_AT),
        completed(
            NEWER_WITH_SECOND_ID,
            FEATURE_B,
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 30),
            NEWER_AT));

    MvcResult result = get("/api/v1/usages");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(
            elementsOf(
                result,
                Set.of(
                    idString(OLDER_WITH_LARGEST_ID),
                    idString(NEWER_WITH_SMALLEST_ID),
                    idString(NEWER_WITH_SECOND_ID))))
        .extracting(element -> element.get("id"))
        .containsExactly(
            idString(NEWER_WITH_SECOND_ID),
            idString(NEWER_WITH_SMALLEST_ID),
            idString(OLDER_WITH_LARGEST_ID));
  }

  @Test
  @DisplayName("一覧の要素は、usagesの全属性を持ち、IDは文字列で返す（操作者を指定せずに参照できる）")
  void shouldListUsageContent() throws Exception {
    saveAll(
        completed(
            NEWER_WITH_SMALLEST_ID,
            FEATURE_A,
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 30),
            NEWER_AT));

    MvcResult result = get("/api/v1/usages");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID)));
    assertThat(elements).hasSize(1);
    Map<String, Object> element = elements.get(0);
    assertThat(element.get("featureName")).isEqualTo(FEATURE_A);
    assertThat(element.get("periodStart")).isEqualTo("2026-11-01");
    assertThat(element.get("periodEnd")).isEqualTo("2026-11-30");
    assertThat(element.get("usageCount")).isEqualTo(1234);
    assertThat(element.get("activeUserCount")).isEqualTo(56);
    assertThat(element.get("accessTrend")).isEqualTo("増加");
    assertThat(element.get("averageUsageMinutes")).isEqualTo(12.5);
    assertThat(element.get("status")).isEqualTo("COMPLETED");
    assertThat(element.get("createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(element.get("updatedAt")).isEqualTo("2026-12-13T10:31:00");
  }

  // ---- 詳細 ----

  @Test
  @DisplayName("IDで参照すると、200で指定したIDの利用状況だけを返す")
  void shouldReturnSelectedUsage() throws Exception {
    saveAll(
        completed(
            NEWER_WITH_SECOND_ID,
            FEATURE_B,
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 30),
            NEWER_AT),
        completed(
            NEWER_WITH_SMALLEST_ID,
            FEATURE_A,
            LocalDate.of(2026, 10, 1),
            LocalDate.of(2026, 10, 31),
            NEWER_AT));

    MvcResult result = get("/api/v1/usages/" + idString(NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.featureName")).isEqualTo(FEATURE_A);
    assertThat(JsonPath.<Object>read(json, "$.periodStart")).isEqualTo("2026-10-01");
    assertThat(JsonPath.<Object>read(json, "$.periodEnd")).isEqualTo("2026-10-31");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName("参照（一覧・詳細）の前後で、利用状況の行の状態・version・更新日時は変わらない（参照は状態遷移を起こさない）")
  void shouldNotChangeUsageWhenViewed() throws Exception {
    LocalDate periodStart = LocalDate.of(2026, 11, 1);
    saveAll(
        completed(
            NEWER_WITH_SMALLEST_ID, FEATURE_A, periodStart, LocalDate.of(2026, 11, 30), NEWER_AT));
    Map<String, Object> before = rowOf(FEATURE_A, periodStart);

    MvcResult listResult = get("/api/v1/usages");
    MvcResult detailResult = get("/api/v1/usages/" + idString(NEWER_WITH_SMALLEST_ID));
    entityManager.flush();

    assertThat(listResult.getResponse().getStatus()).isEqualTo(200);
    assertThat(detailResult.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> after = rowOf(FEATURE_A, periodStart);
    assertThat(after.get("status")).isEqualTo("COMPLETED").isEqualTo(before.get("status"));
    assertThat(after.get("version")).isEqualTo(before.get("version"));
    assertThat(after.get("updated_at")).isEqualTo(before.get("updated_at"));
  }

  @Test
  @DisplayName("存在しない利用状況のIDで参照すると、利用状況が見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingUsage() throws Exception {
    MvcResult result = get("/api/v1/usages/7782999");

    assertProblem(result, 404);
    // 経路がない場合も 404 の Problem Details になるため、利用状況が見つからない例外から作った応答であることを detail で区別する
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.usage(SnowflakeId.of(7_782_999L)).getMessage());
  }

  @Test
  @DisplayName("数値でない利用状況のIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericId() throws Exception {
    MvcResult result = get("/api/v1/usages/abc");

    assertProblem(result, 400);
  }
}
