package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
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
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.agiloom.releaseManagement.spi.HypothesisVerificationStatus;
import undecided.agiloom.releaseManagement.spi.HypothesisVerified;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説の検証（UC-AD-013）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam と保存済みのリリース計画を用意し、コマンド API（POST）から権限の検証ポートの実装
 * （productDiscovery 側の isProductOwnerOrDeveloper）、同じ計画で同じ仮説名の一意性、hypothesis_verifications の行の登録、
 * EVT-AD-009（{@link HypothesisVerified}）の受信までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, VerifyHypothesisMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("仮説の検証の統合テスト（UC-AD-013）")
class VerifyHypothesisMediumTest {

  static final List<HypothesisVerified> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    HypothesisVerifiedRecorder hypothesisVerifiedRecorder() {
      return new HypothesisVerifiedRecorder();
    }
  }

  static class HypothesisVerifiedRecorder {
    @EventListener
    void on(HypothesisVerified event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_150_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_150_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_150_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_150_999L);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);

  private static final String HYPOTHESIS_NAME = "オンボーディング短縮仮説";
  private static final String HYPOTHESIS_CONTENT = "初回ログイン時のチュートリアルを短くすると、7日継続率が上がる";
  private static final String EXPECTED_RESULT = "7日継続率が10ポイント上がる";
  private static final String VERIFICATION_RESULT = "7日継続率は12ポイント上がった";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private HypothesisVerificationRepository hypothesisVerificationRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_500_000L;

  private SnowflakeId productId;
  private SnowflakeId releasePlanId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    productId = createProductWithTeam();
    releasePlanId = createReleasePlan(productId, "1.2.0");
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("AD仮説検証統合テスト用プロダクト")
                .description("UC-AD-013")
                .status(ProductStatus.ACTIVE)
                .createdAt(PLAN_CREATED_AT)
                .updatedAt(PLAN_CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("AD仮説検証統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("PO")
            .smEmployeeId(SM_ID)
            .smName("SM")
            .memberEmployeeIds(List.of(PO_ID, SM_ID, DEVELOPER_ID))
            .product(product)
            .createdAt(PLAN_CREATED_AT)
            .updatedAt(PLAN_CREATED_AT)
            .build());
    return product.getId();
  }

  /** 計画中のリリース計画を保存し、DB に反映する。 */
  private SnowflakeId createReleasePlan(SnowflakeId targetProductId, String targetVersion) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    entityManager.persist(
        ReleasePlan.plan(
            id,
            targetProductId,
            RELEASE_NAME,
            targetVersion,
            PLANNED_DATE,
            null,
            PO_ID,
            PLAN_CREATED_AT));
    entityManager.flush();
    return id;
  }

  /** 本文を組み立てる。verificationResult が null なら検証結果を本文に含めない。 */
  private static String body(
      SnowflakeId actorId,
      String hypothesisName,
      String hypothesisContent,
      String expectedResult,
      @Nullable String verificationResult) {
    String base =
        ("{\"actorEmployeeId\":\"%d\",\"hypothesisName\":\"%s\",\"hypothesisContent\":\"%s\","
                + "\"expectedResult\":\"%s\"")
            .formatted(actorId.value(), hypothesisName, hypothesisContent, expectedResult);
    return verificationResult == null
        ? base + "}"
        : base + ",\"verificationResult\":\"%s\"}".formatted(verificationResult);
  }

  private static String validBody(SnowflakeId actorId) {
    return body(actorId, HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, EXPECTED_RESULT, null);
  }

  private MvcResult post(String targetReleasePlanId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/release-plans/" + targetReleasePlanId + "/hypothesis-verifications")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(SnowflakeId targetReleasePlanId, String body) throws Exception {
    return post(String.valueOf(targetReleasePlanId.value()), body);
  }

  private MvcResult post(String body) throws Exception {
    return post(releasePlanId, body);
  }

  /**
   * 対象の計画の仮説検証の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * リリース計画 ID で行を特定する。
   */
  private Map<String, Object> rowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT release_plan_id, hypothesis_name, hypothesis_content, expected_result,"
            + " verification_result, status, created_by, version, created_at, updated_at"
            + " FROM undecided_ag.hypothesis_verifications WHERE release_plan_id = ?",
        releasePlanId.value());
  }

  private long countInDb(SnowflakeId targetReleasePlanId) {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.hypothesis_verifications WHERE release_plan_id = ?",
            Long.class,
            targetReleasePlanId.value()));
  }

  private long countInDb() {
    return countInDb(releasePlanId);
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

  private void assertNothingStored(MvcResult result, int status) {
    assertProblem(result, status);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー3〜6、後置条件） ----

  @Test
  @DisplayName("POが検証結果なしで記録したとき、201で検証中の仮説検証を返し、hypothesis_verificationsに入力内容・検証中・作成者PO・version 0の行が1件登録される")
  void shouldRecordRowByProductOwner() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId"))
        .isEqualTo(String.valueOf(releasePlanId.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("IN_PROGRESS");
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(String.valueOf(PO_ID.value()));

    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("hypothesis_name")).isEqualTo(HYPOTHESIS_NAME);
    assertThat(row.get("hypothesis_content")).isEqualTo(HYPOTHESIS_CONTENT);
    assertThat(row.get("expected_result")).isEqualTo(EXPECTED_RESULT);
    assertThat(row.get("verification_result")).isNull();
    assertThat(row.get("status")).isEqualTo("IN_PROGRESS");
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
  }

  @Test
  @DisplayName("開発者が検証結果ありで記録したとき、201で検証完了の仮説検証を返し、行の検証結果・状態・作成者が開発者になる（BUC-AD-06 制約2、H4）")
  void shouldRecordCompletedRowByDeveloper() throws Exception {
    MvcResult result =
        post(
            body(
                DEVELOPER_ID,
                HYPOTHESIS_NAME,
                HYPOTHESIS_CONTENT,
                EXPECTED_RESULT,
                VERIFICATION_RESULT));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("COMPLETED");
    assertThat(JsonPath.<Object>read(json, "$.verificationResult")).isEqualTo(VERIFICATION_RESULT);

    Map<String, Object> row = rowInDb();
    assertThat(row.get("verification_result")).isEqualTo(VERIFICATION_RESULT);
    assertThat(row.get("status")).isEqualTo("COMPLETED");
    assertThat(number(row, "created_by")).isEqualTo(DEVELOPER_ID.value());
  }

  @Test
  @DisplayName("検証結果が空白だけのとき、未入力として201で検証中の行を登録し、検証結果はNULLになる（検証結果は任意）")
  void shouldTreatBlankVerificationResultAsMissing() throws Exception {
    MvcResult result =
        post(body(PO_ID, HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, EXPECTED_RESULT, "   "));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("verification_result")).isNull();
    assertThat(row.get("status")).isEqualTo("IN_PROGRESS");
  }

  @Test
  @DisplayName("記録したとき、HypothesisVerified（EVT-AD-009）が1回発行され、応答の仮説検証ID・計画ID・入力内容・状態・作成者・保存した作成日時を持つ（後置条件）")
  void shouldPublishVerifiedOnce() throws Exception {
    MvcResult result =
        post(
            body(
                DEVELOPER_ID,
                HYPOTHESIS_NAME,
                HYPOTHESIS_CONTENT,
                EXPECTED_RESULT,
                VERIFICATION_RESULT));

    assertThat(RECORDED_EVENTS).hasSize(1);
    HypothesisVerified event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.hypothesisVerificationId().value())).isEqualTo(responseId);
    assertThat(event.releasePlanId()).isEqualTo(releasePlanId);
    assertThat(event.hypothesisName()).isEqualTo(HYPOTHESIS_NAME);
    assertThat(event.hypothesisContent()).isEqualTo(HYPOTHESIS_CONTENT);
    assertThat(event.expectedResult()).isEqualTo(EXPECTED_RESULT);
    assertThat(event.verificationResult()).isEqualTo(VERIFICATION_RESULT);
    assertThat(event.status()).isEqualTo(HypothesisVerificationStatus.COMPLETED);
    assertThat(event.createdBy()).isEqualTo(DEVELOPER_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した作成日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.createdAt())
        .isCloseTo(dateTime(rowInDb(), "created_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("仮説が1000文字ちょうどのとき、201で記録できる（UC 制約2の境界）")
  void shouldAcceptMaxLengthHypothesisContent() throws Exception {
    String content = "あ".repeat(HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH);

    MvcResult result = post(body(PO_ID, HYPOTHESIS_NAME, content, EXPECTED_RESULT, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowInDb().get("hypothesis_content")).isEqualTo(content);
  }

  @Test
  @DisplayName("別の計画であれば、同じ仮説名でも201で記録できる（同一性は計画ごと、H5）")
  void shouldAllowSameNameForAnotherPlan() throws Exception {
    SnowflakeId anotherPlanId = createReleasePlan(productId, "1.3.0");
    post(validBody(PO_ID));

    MvcResult second = post(anotherPlanId, validBody(PO_ID));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(countInDb()).isEqualTo(1);
    assertThat(countInDb(anotherPlanId)).isEqualTo(1);
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  @Test
  @DisplayName("同じ計画でも、仮説名が異なれば2件目を201で記録できる（1つの計画に複数の仮説検証、INF-AD-01 と多対1）")
  void shouldAllowAnotherNameForSamePlan() throws Exception {
    post(validBody(PO_ID));

    MvcResult second =
        post(body(PO_ID, "通知頻度仮説", "通知を週1回にすると解約率が下がる", "解約率が1ポイント下がる", null));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(countInDb()).isEqualTo(2);
  }

  // ---- 入力エラー（代替フロー3a・制約1・制約2） ----

  @Test
  @DisplayName("仮説（仮説内容）が空白だけのとき、400となり行は登録されずイベントも発行されない（制約1）")
  void shouldRejectBlankHypothesisContent() throws Exception {
    MvcResult result = post(body(PO_ID, HYPOTHESIS_NAME, "   ", EXPECTED_RESULT, null));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("期待結果が空白だけのとき、400となり行は登録されずイベントも発行されない（制約1）")
  void shouldRejectBlankExpectedResult() throws Exception {
    MvcResult result = post(body(PO_ID, HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, "   ", null));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("仮説が1000文字を1文字超えるとき、400となり行は登録されずイベントも発行されない（制約2）")
  void shouldRejectTooLongHypothesisContent() throws Exception {
    String content = "あ".repeat(HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH + 1);

    MvcResult result = post(body(PO_ID, HYPOTHESIS_NAME, content, EXPECTED_RESULT, null));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("計画IDが数値でないとき、400となる")
  void shouldRejectNonNumericPlanId() throws Exception {
    MvcResult result = post("abc", validBody(PO_ID));

    assertProblem(result, 400);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 権限（PO と開発者のみ、BUC-AD-06 制約2） ----

  @Test
  @DisplayName("SMが記録したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectScrumMaster() throws Exception {
    assertNothingStored(post(validBody(SM_ID)), 403);
  }

  @Test
  @DisplayName("チーム外の従業員が記録したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    assertNothingStored(post(validBody(OUTSIDER_ID)), 403);
  }

  // ---- 対象のリリース計画が存在すること ----

  @Test
  @DisplayName("存在しない計画IDに記録したとき、404となり行は登録されずイベントも発行されない")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = post(missingId, validBody(PO_ID));

    assertProblem(result, 404);
    assertThat(countInDb(missingId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 同一性（INF-AD-06: 仮説名が同じなら同じ仮説検証） ----

  @Test
  @DisplayName("同じ計画に同じ仮説名で2回目の記録をしたとき、409となり、行は1件のまま最初の内容が残り、イベントは最初の1回だけ")
  void shouldRejectSameNameForSamePlan() throws Exception {
    post(validBody(PO_ID));

    MvcResult second =
        post(
            body(
                DEVELOPER_ID,
                HYPOTHESIS_NAME,
                "別の仮説内容",
                "別の期待結果",
                VERIFICATION_RESULT));

    assertProblem(second, 409);
    assertThat(JsonPath.<String>read(second.getResponse().getContentAsString(), "$.detail"))
        .doesNotContainIgnoringCase("same name and target version");
    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("hypothesis_content")).isEqualTo(HYPOTHESIS_CONTENT);
    assertThat(row.get("status")).isEqualTo("IN_PROGRESS");
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("事前の存在確認をすり抜けて同じ計画・同じ仮説名の2件目を保存しようとしても、一意制約で拒否される（同時の記録への備え）")
  void shouldRejectSecondRowByUniqueConstraint() {
    hypothesisVerificationRepository.saveAndFlush(
        HypothesisVerification.record(
            SnowflakeId.of(nextId++),
            releasePlanId,
            HYPOTHESIS_NAME,
            HYPOTHESIS_CONTENT,
            EXPECTED_RESULT,
            null,
            PO_ID,
            PLAN_CREATED_AT));

    assertThatThrownBy(
            () ->
                hypothesisVerificationRepository.saveAndFlush(
                    HypothesisVerification.record(
                        SnowflakeId.of(nextId++),
                        releasePlanId,
                        HYPOTHESIS_NAME,
                        "別の仮説内容",
                        "別の期待結果",
                        null,
                        PO_ID,
                        PLAN_CREATED_AT)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
