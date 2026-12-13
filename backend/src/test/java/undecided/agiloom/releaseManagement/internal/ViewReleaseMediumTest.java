package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースの参照（UC-AD-003）の統合テスト。
 *
 * <p>releases に保存した計画を、参照 API（一覧・ID 指定）から実 DB を通して確かめる。参照は UC-AD-003 の関連アクター
 * （ACT-01 従業員を含む）の全員に許すため、計画は productDiscovery に存在しないプロダクト ID（PO も開発者もいない）で作り、
 * 操作者を指定せずに参照できることを確かめる。
 *
 * <p>一覧は全件を返すため、ほかのテストが残した行の影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("リリースの参照の統合テスト（UC-AD-003）")
class ViewReleaseMediumTest {

  // productDiscovery に存在しないプロダクト ID。参照がプロダクトでの役割を判定しないことを確かめるために使う
  private static final SnowflakeId PRODUCT_WITHOUT_TEAM_ID = SnowflakeId.of(7_769_001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7_769_101L);

  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する
  private static final SnowflakeId OLDEST_WITH_LARGEST_ID = SnowflakeId.of(7_760_030L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_760_010L);
  private static final SnowflakeId NEWER_WITH_MIDDLE_ID = SnowflakeId.of(7_760_020L);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ReleasePlanRepository releasePlanRepository;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  private ReleasePlan save(
      SnowflakeId id,
      String name,
      String targetVersion,
      @Nullable String dependencies,
      LocalDateTime createdAt) {
    ReleasePlan plan =
        releasePlanRepository.save(
            ReleasePlan.plan(
                id,
                PRODUCT_WITHOUT_TEAM_ID,
                name,
                targetVersion,
                LocalDate.of(2027, 1, 15),
                dependencies,
                CREATED_BY,
                createdAt));
    entityManager.flush();
    return plan;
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

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は200で、保存した計画を作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListPlansNewestFirstThenByIdDescending() throws Exception {
    save(OLDEST_WITH_LARGEST_ID, "2027年1月リリース", "1.2.0", null, OLDER_AT);
    save(NEWER_WITH_SMALLEST_ID, "2027年2月リリース", "1.3.0", null, NEWER_AT);
    save(NEWER_WITH_MIDDLE_ID, "2027年3月リリース", "1.4.0", null, NEWER_AT);

    MvcResult result = get("/api/v1/release-plans");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(
            result,
            Set.of(
                idString(OLDEST_WITH_LARGEST_ID),
                idString(NEWER_WITH_SMALLEST_ID),
                idString(NEWER_WITH_MIDDLE_ID)));
    assertThat(elements)
        .extracting(element -> element.get("id"))
        .containsExactly(
            idString(NEWER_WITH_MIDDLE_ID),
            idString(NEWER_WITH_SMALLEST_ID),
            idString(OLDEST_WITH_LARGEST_ID));
  }

  @Test
  @DisplayName("一覧の要素は、releasesに保存した計画の内容と状態を持ち、IDは文字列で返す（PO・開発者のいないプロダクトの計画も、操作者を指定せずに参照できる）")
  void shouldListPlanContentAndStatus() throws Exception {
    save(NEWER_WITH_SMALLEST_ID, "2027年2月リリース", "1.3.0", "認証基盤 2.0 のリリース後に実施する", NEWER_AT);

    MvcResult result = get("/api/v1/release-plans");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID)));
    assertThat(elements).hasSize(1);
    Map<String, Object> element = elements.get(0);
    assertThat(element.get("id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(element.get("productId")).isEqualTo(idString(PRODUCT_WITHOUT_TEAM_ID));
    assertThat(element.get("name")).isEqualTo("2027年2月リリース");
    assertThat(element.get("targetVersion")).isEqualTo("1.3.0");
    assertThat(element.get("plannedDate")).isEqualTo("2027-01-15");
    assertThat(element.get("dependencies")).isEqualTo("認証基盤 2.0 のリリース後に実施する");
    assertThat(element.get("status")).isEqualTo("PLANNED");
    assertThat(element.get("createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(element.get("createdAt")).isNotNull();
    assertThat(element.get("updatedAt")).isEqualTo(element.get("createdAt"));
  }

  // ---- 詳細（基本フロー3・4、既存の照会） ----

  @Test
  @DisplayName("一覧で選んだ計画をIDで参照すると、操作者を指定しなくても200で同じ計画を返す")
  void shouldReturnSelectedPlanById() throws Exception {
    save(NEWER_WITH_SMALLEST_ID, "2027年2月リリース", "1.3.0", null, NEWER_AT);

    MvcResult result = get("/api/v1/release-plans/" + idString(NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.productId"))
        .isEqualTo(idString(PRODUCT_WITHOUT_TEAM_ID));
    assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo("2027年2月リリース");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("PLANNED");
  }

  @Test
  @DisplayName("存在しないIDで参照すると、404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    MvcResult result = get("/api/v1/release-plans/7769999");

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("数値でないIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericId() throws Exception {
    MvcResult result = get("/api/v1/release-plans/abc");

    assertProblem(result, 400);
  }
}
