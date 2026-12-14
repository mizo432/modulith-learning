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
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デプロイ結果の参照（UC-AD-008）の統合テスト。
 *
 * <p>releases に保存した計画と deploy_results に保存したデプロイ結果を、参照 API（一覧・詳細）から実 DB を通して確かめる。参照は
 * UC-AD-008 の関連アクター（ACT-02・ACT-04・ACT-05）の全員に許すため、計画は productDiscovery に存在しないプロダクト ID（PO も
 * 開発者もいない）で作り、操作者を指定せずに参照できることを確かめる。参照は状態を変えない（INF-AD-03 の状態遷移を起こすのは UC-AD-007
 * だけ）ため、参照の前後で行の状態と version が変わらないことも確かめる。
 *
 * <p>一覧は全件を返すため、ほかのテストが残した行の影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("デプロイ結果の参照の統合テスト（UC-AD-008）")
class ViewDeployResultMediumTest {

  // productDiscovery に存在しないプロダクト ID。参照がプロダクトでの役割を判定しないことを確かめるために使う
  private static final SnowflakeId PRODUCT_WITHOUT_TEAM_ID = SnowflakeId.of(7_781_001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7_781_101L);
  private static final SnowflakeId EXECUTED_BY = SnowflakeId.of(7_781_102L);

  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(7_781_201L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(7_781_202L);

  private static final LocalDateTime OLDEST_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);
  private static final LocalDateTime FINISHED_AT = LocalDateTime.of(2026, 12, 13, 10, 37);
  private static final LocalDateTime ROLLED_BACK_AT = LocalDateTime.of(2026, 12, 13, 11, 0);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する。
  // 状態は 4 つとも別にし、状態で絞り込む誤りを区別する
  private static final SnowflakeId OLDEST_WITH_LARGEST_ID = SnowflakeId.of(7_781_340L);
  private static final SnowflakeId OLDER_WITH_THIRD_ID = SnowflakeId.of(7_781_330L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_781_310L);
  private static final SnowflakeId NEWER_WITH_SECOND_ID = SnowflakeId.of(7_781_320L);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ReleasePlanRepository releasePlanRepository;
  @Autowired private DeployResultRepository deployResultRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  private void savePlan(SnowflakeId id, String name, String targetVersion) {
    releasePlanRepository.save(
        ReleasePlan.plan(
            id,
            PRODUCT_WITHOUT_TEAM_ID,
            name,
            targetVersion,
            LocalDate.of(2027, 1, 15),
            null,
            CREATED_BY,
            OLDEST_AT));
    entityManager.flush();
  }

  private static DeployResult started(
      SnowflakeId id, SnowflakeId releasePlanId, String environment, LocalDateTime startedAt) {
    return DeployResult.start(
        id,
        releasePlanId,
        environment,
        "1.2.0",
        "1.1.0 のイメージを再デプロイする",
        EXECUTED_BY,
        startedAt);
  }

  /** デプロイ結果を保存し、参照が DB から読み直すよう永続化コンテキストを空にする。 */
  private void saveAll(DeployResult... results) {
    for (DeployResult result : results) {
      deployResultRepository.saveAndFlush(result);
    }
    entityManager.clear();
  }

  /**
   * 計画のデプロイ結果の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく計画と実行者で
   * 行を特定する（呼び出し側は計画にデプロイ結果を 1 件だけ保存する）。
   */
  private Map<String, Object> rowOfPlan(SnowflakeId releasePlanId) {
    return jdbcTemplate.queryForMap(
        "SELECT status, version FROM undecided_ag.deploy_results"
            + " WHERE release_plan_id = ? AND executed_by = ?",
        releasePlanId.value(),
        EXECUTED_BY.value());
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
  @DisplayName("一覧は200で、4つの状態のデプロイ結果を絞り込まずに、作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListAllStatusesNewestFirstThenByIdDescending() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    DeployResult success = started(OLDEST_WITH_LARGEST_ID, PLAN_A_ID, "本番", OLDEST_AT);
    success.succeed(OLDEST_AT.plusMinutes(5));
    DeployResult failed = started(OLDER_WITH_THIRD_ID, PLAN_A_ID, "ステージング", OLDER_AT);
    failed.fail("イメージを取得できなかった", OLDER_AT.plusMinutes(5));
    DeployResult rollback = started(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "ステージング", NEWER_AT);
    rollback.fail("ヘルスチェックがタイムアウトした", FINISHED_AT);
    rollback.rollback(ROLLED_BACK_AT);
    DeployResult deploying = started(NEWER_WITH_SECOND_ID, PLAN_B_ID, "開発", NEWER_AT);
    saveAll(success, failed, rollback, deploying);

    MvcResult result = get("/api/v1/deploy-results");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(
            result,
            Set.of(
                idString(OLDEST_WITH_LARGEST_ID),
                idString(OLDER_WITH_THIRD_ID),
                idString(NEWER_WITH_SMALLEST_ID),
                idString(NEWER_WITH_SECOND_ID)));
    assertThat(elements)
        .extracting(element -> element.get("id"))
        .containsExactly(
            idString(NEWER_WITH_SECOND_ID),
            idString(NEWER_WITH_SMALLEST_ID),
            idString(OLDER_WITH_THIRD_ID),
            idString(OLDEST_WITH_LARGEST_ID));
    assertThat(elements)
        .extracting(element -> element.get("status"))
        .containsExactly("DEPLOYING", "ROLLBACK", "FAILED", "SUCCESS");
  }

  @Test
  @DisplayName("一覧の要素は、deploy_resultsの全属性を持ち、IDは文字列で返す（PO・開発者のいないプロダクトでも、操作者を指定せずに参照できる）")
  void shouldListDeployResultContent() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    DeployResult success = started(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "本番", NEWER_AT);
    success.succeed(FINISHED_AT);
    saveAll(success);

    MvcResult result = get("/api/v1/deploy-results");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID)));
    assertThat(elements).hasSize(1);
    Map<String, Object> element = elements.get(0);
    assertThat(element.get("releasePlanId")).isEqualTo(idString(PLAN_A_ID));
    assertThat(element.get("environment")).isEqualTo("本番");
    assertThat(element.get("deployVersion")).isEqualTo("1.2.0");
    assertThat(element.get("rollbackProcedure")).isEqualTo("1.1.0 のイメージを再デプロイする");
    assertThat(element.get("status")).isEqualTo("SUCCESS");
    assertThat(element.get("startedAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(element.get("finishedAt")).isEqualTo("2026-12-13T10:37:00");
    assertThat(element.get("errorMessage")).isNull();
    assertThat(element.get("executedBy")).isEqualTo(idString(EXECUTED_BY));
    assertThat(element.get("createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(element.get("updatedAt")).isEqualTo("2026-12-13T10:37:00");
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだデプロイ結果をIDで参照すると、操作者を指定しなくても200でその1件を返し、ロールバックした結果は失敗時のエラーメッセージとロールバックの終了日時を持つ")
  void shouldReturnSelectedRolledBackDeployResult() throws Exception {
    // 同じ計画の別のデプロイ結果も保存し、指定した ID のデプロイ結果だけを返すことを確かめる
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    DeployResult other = started(NEWER_WITH_SECOND_ID, PLAN_B_ID, "本番", NEWER_AT);
    other.succeed(FINISHED_AT);
    DeployResult rollback = started(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "ステージング", NEWER_AT);
    rollback.fail("ヘルスチェックがタイムアウトした", FINISHED_AT);
    rollback.rollback(ROLLED_BACK_AT);
    saveAll(other, rollback);

    MvcResult result = get("/api/v1/deploy-results/" + idString(NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo(idString(PLAN_B_ID));
    assertThat(JsonPath.<Object>read(json, "$.environment")).isEqualTo("ステージング");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("ROLLBACK");
    assertThat(JsonPath.<Object>read(json, "$.errorMessage")).isEqualTo("ヘルスチェックがタイムアウトした");
    assertThat(JsonPath.<Object>read(json, "$.startedAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$.finishedAt")).isEqualTo("2026-12-13T11:00:00");
    assertThat(JsonPath.<Object>read(json, "$.executedBy")).isEqualTo(idString(EXECUTED_BY));
  }

  @Test
  @DisplayName("デプロイ中の結果も詳細を参照でき、終了日時とエラーメッセージはnullで返す")
  void shouldReturnDeployingDeployResult() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(started(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "開発", NEWER_AT));

    MvcResult result = get("/api/v1/deploy-results/" + idString(NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEPLOYING");
    assertThat(JsonPath.<Object>read(json, "$.finishedAt")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.errorMessage")).isNull();
  }

  @Test
  @DisplayName("参照（一覧・詳細）の前後で、デプロイ結果の行の状態とversionは変わらない（参照は状態遷移を起こさない）")
  void shouldNotChangeDeployResultWhenViewed() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(started(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "開発", NEWER_AT));
    Map<String, Object> before = rowOfPlan(PLAN_A_ID);

    MvcResult listResult = get("/api/v1/deploy-results");
    MvcResult detailResult = get("/api/v1/deploy-results/" + idString(NEWER_WITH_SMALLEST_ID));
    entityManager.flush();

    assertThat(listResult.getResponse().getStatus()).isEqualTo(200);
    assertThat(detailResult.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> after = rowOfPlan(PLAN_A_ID);
    assertThat(after.get("status")).isEqualTo("DEPLOYING").isEqualTo(before.get("status"));
    assertThat(after.get("version")).isEqualTo(before.get("version"));
  }

  @Test
  @DisplayName("存在しないデプロイ結果のIDで参照すると、デプロイ結果が見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingDeployResult() throws Exception {
    MvcResult result = get("/api/v1/deploy-results/7781999");

    assertProblem(result, 404);
    // 経路がない場合も 404 の Problem Details になるため、デプロイ結果が見つからない例外から作った応答であることを detail で区別する
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.deployResult(SnowflakeId.of(7_781_999L)).getMessage());
  }

  @Test
  @DisplayName("数値でないデプロイ結果のIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericId() throws Exception {
    MvcResult result = get("/api/v1/deploy-results/abc");

    assertProblem(result, 400);
  }
}
