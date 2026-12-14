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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricDefined;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標の定義（UC-AD-010）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam と保存済みのリリース計画を用意し、コマンド API（POST）から権限の検証ポートの実装
 * （productDiscovery 側の isProductOwner）、同じ計画で同じ指標名の一意性、release_success_metrics の行の登録、EVT-AD-007
 * （{@link ReleaseSuccessMetricDefined}）の受信までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  DefineReleaseSuccessMetricMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("成功指標の定義の統合テスト（UC-AD-010）")
class DefineReleaseSuccessMetricMediumTest {

  static final List<ReleaseSuccessMetricDefined> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReleaseSuccessMetricDefinedRecorder releaseSuccessMetricDefinedRecorder() {
      return new ReleaseSuccessMetricDefinedRecorder();
    }
  }

  static class ReleaseSuccessMetricDefinedRecorder {
    @EventListener
    void on(ReleaseSuccessMetricDefined event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_140_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_140_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_140_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_140_999L);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);

  private static final String NAME = "週次アクティブユーザー数";
  private static final long TARGET_VALUE = 1200L;
  private static final String MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String MEASUREMENT_FREQUENCY = "WEEKLY";
  private static final String UNIT = "人";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ReleaseSuccessMetricRepository releaseSuccessMetricRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_400_000L;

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
                .name("AD成功指標統合テスト用プロダクト")
                .description("UC-AD-010")
                .status(ProductStatus.ACTIVE)
                .createdAt(PLAN_CREATED_AT)
                .updatedAt(PLAN_CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("AD成功指標統合テスト用チーム")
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

  private static String body(
      SnowflakeId actorId, String name, String targetValueToken, String measurementMethod) {
    return ("{\"actorEmployeeId\":\"%d\",\"name\":\"%s\",\"targetValue\":%s,"
            + "\"measurementMethod\":\"%s\",\"measurementFrequency\":\"%s\",\"unit\":\"%s\"}")
        .formatted(
            actorId.value(),
            name,
            targetValueToken,
            measurementMethod,
            MEASUREMENT_FREQUENCY,
            UNIT);
  }

  private static String validBody(SnowflakeId actorId) {
    return body(actorId, NAME, String.valueOf(TARGET_VALUE), MEASUREMENT_METHOD);
  }

  private MvcResult post(String targetReleasePlanId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/release-plans/" + targetReleasePlanId + "/success-metrics")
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
   * 対象の計画の成功指標の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * リリース計画 ID で行を特定する。
   */
  private Map<String, Object> rowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT release_plan_id, name, target_value, measurement_method, measurement_frequency,"
            + " unit, status, created_by, version, created_at, updated_at"
            + " FROM undecided_ag.release_success_metrics WHERE release_plan_id = ?",
        releasePlanId.value());
  }

  private long countInDb(SnowflakeId targetReleasePlanId) {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.release_success_metrics WHERE release_plan_id = ?",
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
  @DisplayName("POが定義したとき、201で定義済の成功指標を返し、release_success_metricsに入力内容・定義済・作成者PO・version 0の行が1件登録される")
  void shouldDefineRowByProductOwner() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId"))
        .isEqualTo(String.valueOf(releasePlanId.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEFINED");
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(String.valueOf(PO_ID.value()));

    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("name")).isEqualTo(NAME);
    assertThat(number(row, "target_value")).isEqualTo(TARGET_VALUE);
    assertThat(row.get("measurement_method")).isEqualTo(MEASUREMENT_METHOD);
    assertThat(row.get("measurement_frequency")).isEqualTo(MEASUREMENT_FREQUENCY);
    assertThat(row.get("unit")).isEqualTo(UNIT);
    assertThat(row.get("status")).isEqualTo("DEFINED");
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
  }

  @Test
  @DisplayName("定義したとき、ReleaseSuccessMetricDefined（EVT-AD-007）が1回発行され、応答の指標ID・計画ID・入力内容・作成者PO・保存した作成日時を持つ（後置条件）")
  void shouldPublishDefinedOnce() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ReleaseSuccessMetricDefined event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.successMetricId().value())).isEqualTo(responseId);
    assertThat(event.releasePlanId()).isEqualTo(releasePlanId);
    assertThat(event.name()).isEqualTo(NAME);
    assertThat(event.targetValue()).isEqualTo(TARGET_VALUE);
    assertThat(event.measurementMethod()).isEqualTo(MEASUREMENT_METHOD);
    assertThat(event.measurementFrequency()).isEqualTo(MEASUREMENT_FREQUENCY);
    assertThat(event.unit()).isEqualTo(UNIT);
    assertThat(event.createdBy()).isEqualTo(PO_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した作成日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.createdAt())
        .isCloseTo(dateTime(rowInDb(), "created_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("別の計画であれば、同じ指標名でも201で定義できる（同一性は計画ごと、INF-AD-01 と多対1）")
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
  @DisplayName("同じ計画でも、指標名が異なれば2件目を201で定義できる（1つの計画に複数の成功指標）")
  void shouldAllowAnotherNameForSamePlan() throws Exception {
    post(validBody(PO_ID));

    MvcResult second =
        post(body(PO_ID, "月次継続率", String.valueOf(80), "月初と月末のアクティブユーザーの比率"));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(countInDb()).isEqualTo(2);
  }

  // ---- 入力エラー（代替フロー3a・制約1・制約2） ----

  @Test
  @DisplayName("測定方法が空白だけのとき、400となり行は登録されずイベントも発行されない（制約1）")
  void shouldRejectBlankMeasurementMethod() throws Exception {
    MvcResult result = post(body(PO_ID, NAME, String.valueOf(TARGET_VALUE), "   "));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("目標値が小数（1.5）のとき、400となり行は登録されずイベントも発行されない（制約2）")
  void shouldRejectFractionalTargetValue() throws Exception {
    MvcResult result = post(body(PO_ID, NAME, "1.5", MEASUREMENT_METHOD));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("目標値が0のとき、400となり行は登録されずイベントも発行されない（制約2）")
  void shouldRejectZeroTargetValue() throws Exception {
    MvcResult result = post(body(PO_ID, NAME, "0", MEASUREMENT_METHOD));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("指標名が最大文字数を1文字超えるとき、400となり行は登録されずイベントも発行されない（ADR-002）")
  void shouldRejectTooLongName() throws Exception {
    String name = "あ".repeat(ReleaseSuccessMetric.NAME_MAX_LENGTH + 1);

    MvcResult result = post(body(PO_ID, name, String.valueOf(TARGET_VALUE), MEASUREMENT_METHOD));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("計画IDが数値でないとき、400となる")
  void shouldRejectNonNumericPlanId() throws Exception {
    MvcResult result = post("abc", validBody(PO_ID));

    assertProblem(result, 400);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 権限（PO のみ、BUC-AD-05 制約2） ----

  @Test
  @DisplayName("開発者が定義したとき、403となり行は登録されずイベントも発行されない（開発者はPOでない）")
  void shouldRejectDeveloper() throws Exception {
    assertNothingStored(post(validBody(DEVELOPER_ID)), 403);
  }

  @Test
  @DisplayName("SMが定義したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectScrumMaster() throws Exception {
    assertNothingStored(post(validBody(SM_ID)), 403);
  }

  @Test
  @DisplayName("チーム外の従業員が定義したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    assertNothingStored(post(validBody(OUTSIDER_ID)), 403);
  }

  // ---- 前置条件（リリース計画が存在すること） ----

  @Test
  @DisplayName("存在しない計画IDに定義したとき、404となり行は登録されずイベントも発行されない")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = post(missingId, validBody(PO_ID));

    assertProblem(result, 404);
    assertThat(countInDb(missingId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 同一性（INF-AD-05: 指標名が同じなら同じ成功指標） ----

  @Test
  @DisplayName("同じ計画に同じ指標名で2回目の定義をしたとき、409となり、行は1件のまま最初の内容が残り、イベントは最初の1回だけ")
  void shouldRejectSameNameForSamePlan() throws Exception {
    post(validBody(PO_ID));

    MvcResult second = post(body(PO_ID, NAME, "999", "別の測定方法"));

    assertProblem(second, 409);
    assertThat(
            JsonPath.<String>read(second.getResponse().getContentAsString(), "$.detail"))
        .doesNotContainIgnoringCase("same name and target version");
    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(number(row, "target_value")).isEqualTo(TARGET_VALUE);
    assertThat(row.get("measurement_method")).isEqualTo(MEASUREMENT_METHOD);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("事前の存在確認をすり抜けて同じ計画・同じ指標名の2件目を保存しようとしても、一意制約で拒否される（同時の定義への備え）")
  void shouldRejectSecondRowByUniqueConstraint() {
    releaseSuccessMetricRepository.saveAndFlush(
        ReleaseSuccessMetric.define(
            SnowflakeId.of(nextId++),
            releasePlanId,
            NAME,
            TARGET_VALUE,
            MEASUREMENT_METHOD,
            MEASUREMENT_FREQUENCY,
            UNIT,
            PO_ID,
            PLAN_CREATED_AT));

    assertThatThrownBy(
            () ->
                releaseSuccessMetricRepository.saveAndFlush(
                    ReleaseSuccessMetric.define(
                        SnowflakeId.of(nextId++),
                        releasePlanId,
                        NAME,
                        999L,
                        "別の測定方法",
                        MEASUREMENT_FREQUENCY,
                        UNIT,
                        PO_ID,
                        PLAN_CREATED_AT)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
