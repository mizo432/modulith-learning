package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.releaseManagement.spi.DeployExecuted;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.agiloom.releaseManagement.spi.DeployResultStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デプロイ実行（UC-AD-007）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam と保存済みのリリース計画を用意し、コマンド API（POST）から権限の検証ポートの実装（productDiscovery
 * 側）、deploy_results の行の登録、EVT-AD-005（{@link DeployExecuted}）の受信までを通して確かめる。ES-04 は外部システムのため、
 * {@code @Primary} のスタブで置き換え、依頼された内容を記録して、返す結果をテストごとに決める。拒否した場合は行もイベントもなく、
 * ES-04 にも依頼しないことを確かめる。ES-04 に接続できない場合は {@link ExecuteDeployPipelineFailureMediumTest} で確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ExecuteDeployMediumTest.StubConfiguration.class})
@Transactional
@DisplayName("デプロイ実行の統合テスト（UC-AD-007）")
class ExecuteDeployMediumTest {

  static final List<DeployExecuted> RECORDED_EVENTS = new CopyOnWriteArrayList<>();
  static final List<PipelineCall> PIPELINE_CALLS = new CopyOnWriteArrayList<>();
  static volatile DeployPipelineResult pipelineResult =
      new DeployPipelineResult(DeployResultStatus.SUCCESS, null);

  /** ES-04 に依頼された内容。 */
  record PipelineCall(
      SnowflakeId releasePlanId,
      String environment,
      String deployVersion,
      @Nullable String rollbackProcedure) {}

  @TestConfiguration
  static class StubConfiguration {
    @Bean
    DeployExecutedRecorder deployExecutedRecorder() {
      return new DeployExecutedRecorder();
    }

    /** ES-04 のスタブ。依頼された内容を記録し、{@link #pipelineResult} を返す。 */
    @Bean
    @Primary
    DeployPipelineClient stubDeployPipelineClient() {
      return new DeployPipelineClient(RestClient.create(), null) {
        @Override
        DeployPipelineResult deploy(
            SnowflakeId releasePlanId,
            String environment,
            String deployVersion,
            @Nullable String rollbackProcedure) {
          PIPELINE_CALLS.add(
              new PipelineCall(releasePlanId, environment, deployVersion, rollbackProcedure));
          return pipelineResult;
        }
      };
    }
  }

  static class DeployExecutedRecorder {
    @EventListener
    void on(DeployExecuted event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_150_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_150_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_150_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_150_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);

  private static final String ENVIRONMENT = "ステージング";
  private static final String DEPLOY_VERSION = "1.2.0-rc1";
  private static final String ROLLBACK_PROCEDURE = "1.1.0 のイメージを再デプロイする";
  private static final String ERROR_MESSAGE = "ヘルスチェックがタイムアウトした";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_500_000L;

  private SnowflakeId productId;
  private SnowflakeId releasePlanId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    PIPELINE_CALLS.clear();
    pipelineResult = new DeployPipelineResult(DeployResultStatus.SUCCESS, null);
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    productId = createProductWithTeam();
    releasePlanId = createReleasePlan(productId);
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("ADデプロイ統合テスト用プロダクト")
                .description("UC-AD-007")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("ADデプロイ統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("PO")
            .smEmployeeId(SM_ID)
            .smName("SM")
            .memberEmployeeIds(List.of(PO_ID, SM_ID, DEVELOPER_ID))
            .product(product)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return product.getId();
  }

  /** 計画中のリリース計画を保存し、DB に反映する。 */
  private SnowflakeId createReleasePlan(SnowflakeId productId) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    entityManager.persist(
        ReleasePlan.plan(
            id, productId, RELEASE_NAME, TARGET_VERSION, PLANNED_DATE, null, PO_ID, CREATED_AT));
    entityManager.flush();
    return id;
  }

  private static String body(
      SnowflakeId actorId,
      String environment,
      String deployVersion,
      @Nullable String rollbackProcedure) {
    StringBuilder json =
        new StringBuilder(
            "{\"actorEmployeeId\":\"%d\",\"environment\":\"%s\",\"deployVersion\":\"%s\""
                .formatted(actorId.value(), environment, deployVersion));
    if (rollbackProcedure != null) {
      json.append(",\"rollbackProcedure\":\"%s\"".formatted(rollbackProcedure));
    }
    return json.append("}").toString();
  }

  private static String validBody(SnowflakeId actorId) {
    return body(actorId, ENVIRONMENT, DEPLOY_VERSION, ROLLBACK_PROCEDURE);
  }

  private MvcResult post(String targetReleasePlanId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/release-plans/" + targetReleasePlanId + "/deploy-results")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(String body) throws Exception {
    return post(String.valueOf(releasePlanId.value()), body);
  }

  /**
   * 対象の計画のデプロイ結果の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * リリース計画 ID で行を特定する。
   */
  private List<Map<String, Object>> rowsInDb(SnowflakeId targetReleasePlanId) {
    return jdbcTemplate.queryForList(
        "SELECT release_plan_id, environment, deploy_version, rollback_procedure, status,"
            + " started_at, finished_at, error_message, executed_by, version, created_at,"
            + " updated_at FROM undecided_ag.deploy_results WHERE release_plan_id = ?",
        targetReleasePlanId.value());
  }

  private Map<String, Object> singleRowInDb() {
    List<Map<String, Object>> rows = rowsInDb(releasePlanId);
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private long countAllInDb() {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.deploy_results", Long.class));
  }

  private String planStatusInDb() {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT status FROM undecided_ag.releases WHERE product_id = ?",
            String.class,
            productId.value()));
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static LocalDateTime dateTime(Map<String, Object> row, String column) {
    return ((Timestamp) Objects.requireNonNull(row.get(column))).toLocalDateTime();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  /** 拒否した場合: 行もイベントもなく、ES-04 にも依頼していない。 */
  private void assertNothingHappened() {
    assertThat(countAllInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
    assertThat(PIPELINE_CALLS).isEmpty();
  }

  // ---- 正常系（基本フロー3〜6、後置条件） ----

  @Test
  @DisplayName("開発者が実行し、ES-04が成功を返したとき、201で結果を返し、計画に関連付けた成功の行が1件登録される")
  void shouldRegisterSucceededDeployByDeveloper() throws Exception {
    MvcResult result = post(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId"))
        .isEqualTo(String.valueOf(releasePlanId.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("SUCCESS");
    assertThat(JsonPath.<Object>read(json, "$.executedBy"))
        .isEqualTo(String.valueOf(DEVELOPER_ID.value()));

    Map<String, Object> row = singleRowInDb();
    assertThat(row.get("environment")).isEqualTo(ENVIRONMENT);
    assertThat(row.get("deploy_version")).isEqualTo(DEPLOY_VERSION);
    assertThat(row.get("rollback_procedure")).isEqualTo(ROLLBACK_PROCEDURE);
    assertThat(row.get("status")).isEqualTo("SUCCESS");
    assertThat(row.get("error_message")).isNull();
    assertThat(number(row, "executed_by")).isEqualTo(DEVELOPER_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "finished_at")).isAfterOrEqualTo(dateTime(row, "started_at"));
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(row, "started_at"));
  }

  @Test
  @DisplayName("ES-04には、パスの計画ID・環境・バージョン・ロールバック手順で1回だけ依頼する（基本フロー4）")
  void shouldRequestDeployToPipelineOnce() throws Exception {
    post(validBody(DEVELOPER_ID));

    assertThat(PIPELINE_CALLS)
        .containsExactly(
            new PipelineCall(releasePlanId, ENVIRONMENT, DEPLOY_VERSION, ROLLBACK_PROCEDURE));
  }

  @Test
  @DisplayName("DeployExecuted（EVT-AD-005）が1回発行され、応答のID・計画ID・環境・バージョン・状態・実行者・開始・終了日時を持つ（後置条件）")
  void shouldPublishDeployExecutedOnce() throws Exception {
    MvcResult result = post(validBody(DEVELOPER_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    DeployExecuted event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.deployResultId().value())).isEqualTo(responseId);
    assertThat(event.releasePlanId()).isEqualTo(releasePlanId);
    assertThat(event.environment()).isEqualTo(ENVIRONMENT);
    assertThat(event.deployVersion()).isEqualTo(DEPLOY_VERSION);
    assertThat(event.status()).isEqualTo(DeployResultStatus.SUCCESS);
    assertThat(event.executedBy()).isEqualTo(DEVELOPER_ID);
    Map<String, Object> row = singleRowInDb();
    // DB の timestamp はマイクロ秒精度のため、保存した日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.startedAt())
        .isCloseTo(dateTime(row, "started_at"), within(1, ChronoUnit.MILLIS));
    assertThat(event.finishedAt())
        .isCloseTo(dateTime(row, "finished_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("ES-04が失敗を返したとき、失敗とエラーメッセージを記録した行が登録される")
  void shouldRegisterFailedDeploy() throws Exception {
    pipelineResult = new DeployPipelineResult(DeployResultStatus.FAILED, ERROR_MESSAGE);

    MvcResult result = post(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = singleRowInDb();
    assertThat(row.get("status")).isEqualTo("FAILED");
    assertThat(row.get("error_message")).isEqualTo(ERROR_MESSAGE);
    assertThat(row.get("finished_at")).isNotNull();
    assertThat(RECORDED_EVENTS)
        .singleElement()
        .satisfies(event -> assertThat(event.status()).isEqualTo(DeployResultStatus.FAILED));
  }

  @Test
  @DisplayName("ES-04がロールバックを返したとき、ロールバックの行が登録される（失敗→ロールバック）")
  void shouldRegisterRolledBackDeploy() throws Exception {
    pipelineResult = new DeployPipelineResult(DeployResultStatus.ROLLBACK, ERROR_MESSAGE);

    MvcResult result = post(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = singleRowInDb();
    assertThat(row.get("status")).isEqualTo("ROLLBACK");
    assertThat(row.get("error_message")).isEqualTo(ERROR_MESSAGE);
  }

  @Test
  @DisplayName("ES-04がデプロイ中を返したとき、デプロイ中・終了日時なしの行が登録される（初期状態）")
  void shouldRegisterDeployingDeploy() throws Exception {
    pipelineResult = new DeployPipelineResult(DeployResultStatus.DEPLOYING, null);

    MvcResult result = post(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = singleRowInDb();
    assertThat(row.get("status")).isEqualTo("DEPLOYING");
    assertThat(row.get("finished_at")).isNull();
  }

  @Test
  @DisplayName("同じ計画に2回実行したとき、デプロイ結果が2件登録される（INF-AD-01 と多対1）")
  void shouldRegisterManyResultsForOnePlan() throws Exception {
    post(validBody(DEVELOPER_ID));
    post(body(DEVELOPER_ID, "本番", DEPLOY_VERSION, null));

    assertThat(rowsInDb(releasePlanId))
        .extracting(row -> row.get("environment"))
        .containsExactlyInAnyOrder(ENVIRONMENT, "本番");
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  @Test
  @DisplayName("ロールバック手順を省略したとき、NULLで登録される（INF-AD-03 任意）")
  void shouldStoreNullRollbackProcedureWhenOmitted() throws Exception {
    MvcResult result = post(body(DEVELOPER_ID, ENVIRONMENT, DEPLOY_VERSION, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(singleRowInDb().get("rollback_procedure")).isNull();
  }

  @Test
  @DisplayName("環境・バージョン・ロールバック手順が最大文字数ちょうどのとき、そのまま保存される（ADR-002）")
  void shouldStoreMaxLengthValues() throws Exception {
    String environment = "あ".repeat(DeployResult.ENVIRONMENT_MAX_LENGTH);
    String deployVersion = "1".repeat(DeployResult.DEPLOY_VERSION_MAX_LENGTH);
    String rollbackProcedure = "う".repeat(DeployResult.ROLLBACK_PROCEDURE_MAX_LENGTH);

    MvcResult result = post(body(DEVELOPER_ID, environment, deployVersion, rollbackProcedure));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = singleRowInDb();
    assertThat(row.get("environment")).isEqualTo(environment);
    assertThat(row.get("deploy_version")).isEqualTo(deployVersion);
    assertThat(row.get("rollback_procedure")).isEqualTo(rollbackProcedure);
  }

  @Test
  @DisplayName("デプロイを実行しても、リリース計画の状態は変わらない（docs/plans/issue-780-plan.md D1）")
  void shouldNotChangeReleasePlanStatus() throws Exception {
    post(validBody(DEVELOPER_ID));

    assertThat(planStatusInDb()).isEqualTo("PLANNED");
  }

  // ---- 権限（BUC-AD-03 制約2: デプロイの実行は開発者のみ） ----

  @Test
  @DisplayName("POが実行したとき、403となり、ES-04に依頼せず、行もイベントもない")
  void shouldRejectProductOwner() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertProblem(result, 403);
    assertNothingHappened();
  }

  @Test
  @DisplayName("SMが実行したとき、403となり、ES-04に依頼せず、行もイベントもない")
  void shouldRejectScrumMaster() throws Exception {
    MvcResult result = post(validBody(SM_ID));

    assertProblem(result, 403);
    assertNothingHappened();
  }

  @Test
  @DisplayName("チーム外の従業員が実行したとき、403となり、ES-04に依頼せず、行もイベントもない")
  void shouldRejectOutsider() throws Exception {
    MvcResult result = post(validBody(OUTSIDER_ID));

    assertProblem(result, 403);
    assertNothingHappened();
  }

  // ---- 前置条件・入力エラー ----

  @Test
  @DisplayName("存在しない計画IDに実行したとき、404となり、ES-04に依頼せず、行もイベントもない（前置条件）")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    MvcResult result =
        post(String.valueOf(SnowflakeId.of(nextId++).value()), validBody(DEVELOPER_ID));

    assertProblem(result, 404);
    assertNothingHappened();
  }

  @Test
  @DisplayName("計画IDが数値でないとき、400となり、ES-04に依頼せず、行もイベントもない")
  void shouldRejectNonNumericReleasePlanId() throws Exception {
    MvcResult result = post("abc", validBody(DEVELOPER_ID));

    assertProblem(result, 400);
    assertNothingHappened();
  }

  @Test
  @DisplayName("環境が空白だけのとき、400となり、ES-04に依頼せず、行もイベントもない（BUC-AD-03 制約1）")
  void shouldRejectBlankEnvironment() throws Exception {
    MvcResult result = post(body(DEVELOPER_ID, "  ", DEPLOY_VERSION, null));

    assertProblem(result, 400);
    assertNothingHappened();
  }

  @Test
  @DisplayName("バージョンが最大文字数を1文字超えるとき、400となり、ES-04に依頼せず、行もイベントもない")
  void shouldRejectTooLongDeployVersion() throws Exception {
    MvcResult result =
        post(
            body(
                DEVELOPER_ID,
                ENVIRONMENT,
                "1".repeat(DeployResult.DEPLOY_VERSION_MAX_LENGTH + 1),
                null));

    assertProblem(result, 400);
    assertNothingHappened();
  }
}
