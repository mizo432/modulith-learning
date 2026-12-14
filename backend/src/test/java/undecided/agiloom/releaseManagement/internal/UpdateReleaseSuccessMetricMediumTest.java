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
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標の更新（UC-AD-011）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam と保存済みのリリース計画・定義済の成功指標を用意し、コマンド API（PUT）から権限の検証ポートの実装
 * （productDiscovery 側の isProductOwner）、release_success_metrics の行の更新（version による楽観ロック）、EVT-AD-008
 * （{@link ReleaseSuccessMetricUpdated}）の受信までを通して確かめる。応答は永続化コンテキストの値でも正しく見えるため、DB の値は
 * 必ず JdbcTemplate で行を読み直して確かめる（列が UPDATE の対象から外れている誤りを検出する）。拒否した場合は行が変わらず、
 * イベントも発行されないことを確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  UpdateReleaseSuccessMetricMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("成功指標の更新の統合テスト（UC-AD-011）")
class UpdateReleaseSuccessMetricMediumTest {

  static final List<ReleaseSuccessMetricUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReleaseSuccessMetricUpdatedRecorder releaseSuccessMetricUpdatedRecorder() {
      return new ReleaseSuccessMetricUpdatedRecorder();
    }
  }

  static class ReleaseSuccessMetricUpdatedRecorder {
    @EventListener
    void on(ReleaseSuccessMetricUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_140_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_140_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_140_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_140_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);

  private static final String NAME = "週次アクティブユーザー数";
  private static final String UNIT = "人";
  private static final long OLD_TARGET_VALUE = 1200L;
  private static final String OLD_MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String OLD_MEASUREMENT_FREQUENCY = "WEEKLY";

  private static final long NEW_TARGET_VALUE = 1500L;
  private static final String NEW_MEASUREMENT_METHOD = "製品分析ツールの週次レポートの値を使う";
  private static final String NEW_MEASUREMENT_FREQUENCY = "EVERY_SPRINT";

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
  private SnowflakeId metricId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    productId = createProductWithTeam();
    releasePlanId = createReleasePlan(productId, "1.2.0");
    metricId = createDefinedMetric(releasePlanId);
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("AD成功指標更新統合テスト用プロダクト")
                .description("UC-AD-011")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("AD成功指標更新統合テスト用チーム")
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

  /** 計画中のリリース計画を保存し、DB に反映する。同じプロダクトのリリース名・対象バージョンは一意のため、対象バージョンを指定する。 */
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
            CREATED_AT));
    entityManager.flush();
    return id;
  }

  /** PO が作成日時 CREATED_AT で定義した定義済の成功指標を保存し、DB に反映する。 */
  private SnowflakeId createDefinedMetric(SnowflakeId targetReleasePlanId) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    releaseSuccessMetricRepository.saveAndFlush(
        ReleaseSuccessMetric.define(
            id,
            targetReleasePlanId,
            NAME,
            OLD_TARGET_VALUE,
            OLD_MEASUREMENT_METHOD,
            OLD_MEASUREMENT_FREQUENCY,
            UNIT,
            PO_ID,
            CREATED_AT));
    return id;
  }

  /**
   * 対象の指標の状態を DB の行で直接書き換える。状態の遷移は UC-AD-011 の範囲外のため、サービスが DB から読み直すよう永続化
   * コンテキストを空にする。
   */
  private void setStatusInDb(String status) {
    jdbcTemplate.update(
        "UPDATE undecided_ag.release_success_metrics SET status = ? WHERE release_plan_id = ?",
        status,
        releasePlanId.value());
    entityManager.clear();
  }

  private static String body(
      SnowflakeId actorId,
      String targetValueToken,
      String measurementMethod,
      String measurementFrequency) {
    return ("{\"actorEmployeeId\":\"%d\",\"targetValue\":%s,"
            + "\"measurementMethod\":\"%s\",\"measurementFrequency\":\"%s\"}")
        .formatted(actorId.value(), targetValueToken, measurementMethod, measurementFrequency);
  }

  private static String newValuesBody(SnowflakeId actorId) {
    return body(
        actorId,
        String.valueOf(NEW_TARGET_VALUE),
        NEW_MEASUREMENT_METHOD,
        NEW_MEASUREMENT_FREQUENCY);
  }

  private MvcResult put(String targetReleasePlanId, String targetMetricId, String body)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/release-plans/"
                            + targetReleasePlanId
                            + "/success-metrics/"
                            + targetMetricId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の UPDATE を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult put(SnowflakeId targetReleasePlanId, SnowflakeId targetMetricId, String body)
      throws Exception {
    return put(
        String.valueOf(targetReleasePlanId.value()),
        String.valueOf(targetMetricId.value()),
        body);
  }

  private MvcResult put(String body) throws Exception {
    return put(releasePlanId, metricId, body);
  }

  /**
   * 計画の成功指標の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * リリース計画 ID で行を特定する（計画ごとに成功指標は 1 件だけ用意する）。
   */
  private Map<String, Object> rowInDb(SnowflakeId targetReleasePlanId) {
    return jdbcTemplate.queryForMap(
        "SELECT release_plan_id, name, target_value, measurement_method, measurement_frequency,"
            + " unit, status, created_by, version, created_at, updated_at"
            + " FROM undecided_ag.release_success_metrics WHERE release_plan_id = ?",
        targetReleasePlanId.value());
  }

  private Map<String, Object> rowInDb() {
    return rowInDb(releasePlanId);
  }

  private long countInDb(SnowflakeId targetReleasePlanId) {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.release_success_metrics WHERE release_plan_id = ?",
            Long.class,
            targetReleasePlanId.value()));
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

  /** 行の 3 項目・version・更新日時が定義したときのままであることを確かめる。 */
  private static void assertRowUnchanged(Map<String, Object> row) {
    assertThat(number(row, "target_value")).isEqualTo(OLD_TARGET_VALUE);
    assertThat(row.get("measurement_method")).isEqualTo(OLD_MEASUREMENT_METHOD);
    assertThat(row.get("measurement_frequency")).isEqualTo(OLD_MEASUREMENT_FREQUENCY);
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(CREATED_AT);
  }

  private void assertRowUnchanged() {
    assertRowUnchanged(rowInDb());
  }

  private void assertRejected(MvcResult result, int status) {
    assertProblem(result, status);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー4〜6、後置条件） ----

  @Test
  @DisplayName("POが更新したとき、200で更新後の成功指標を返し、release_success_metricsの同じ行が目標値・測定方法・測定頻度・更新日時を新しい値にしてversion 1になる")
  void shouldUpdateRowByProductOwner() throws Exception {
    MvcResult result = put(newValuesBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(String.valueOf(metricId.value()));
    assertThat(JsonPath.<Number>read(json, "$.targetValue").longValue())
        .isEqualTo(NEW_TARGET_VALUE);
    assertThat(JsonPath.<Object>read(json, "$.measurementMethod"))
        .isEqualTo(NEW_MEASUREMENT_METHOD);
    assertThat(JsonPath.<Object>read(json, "$.measurementFrequency"))
        .isEqualTo(NEW_MEASUREMENT_FREQUENCY);

    assertThat(countInDb(releasePlanId)).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(number(row, "target_value")).isEqualTo(NEW_TARGET_VALUE);
    assertThat(row.get("measurement_method")).isEqualTo(NEW_MEASUREMENT_METHOD);
    assertThat(row.get("measurement_frequency")).isEqualTo(NEW_MEASUREMENT_FREQUENCY);
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "updated_at")).isAfter(CREATED_AT);
  }

  @Test
  @DisplayName("更新しても、計画ID・指標名・単位・状態（定義済）・作成者（PO）・作成日時の列は変わらない（U1・U4）")
  void shouldKeepNonEditableColumns() throws Exception {
    MvcResult result = put(newValuesBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(number(row, "release_plan_id")).isEqualTo(releasePlanId.value());
    assertThat(row.get("name")).isEqualTo(NAME);
    assertThat(row.get("unit")).isEqualTo(UNIT);
    assertThat(row.get("status")).isEqualTo("DEFINED");
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(dateTime(row, "created_at")).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("本文に指標名・単位を含めても、それらは更新しない（UC の修正対象は目標値・測定方法・頻度だけ、U4）")
  void shouldIgnoreNameAndUnitInBody() throws Exception {
    String bodyWithNameAndUnit =
        ("{\"actorEmployeeId\":\"%d\",\"name\":\"別の指標名\",\"unit\":\"件\",\"targetValue\":%d,"
                + "\"measurementMethod\":\"%s\",\"measurementFrequency\":\"%s\"}")
            .formatted(
                PO_ID.value(), NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY);

    MvcResult result = put(bodyWithNameAndUnit);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("name")).isEqualTo(NAME);
    assertThat(row.get("unit")).isEqualTo(UNIT);
    assertThat(number(row, "target_value")).isEqualTo(NEW_TARGET_VALUE);
  }

  @Test
  @DisplayName("更新したとき、ReleaseSuccessMetricUpdated（EVT-AD-008）が1回発行され、応答の指標ID・計画ID・更新後の値・更新者PO・保存した更新日時を持つ（後置条件）")
  void shouldPublishUpdatedOnce() throws Exception {
    MvcResult result = put(newValuesBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ReleaseSuccessMetricUpdated event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.successMetricId().value())).isEqualTo(responseId);
    assertThat(event.releasePlanId()).isEqualTo(releasePlanId);
    assertThat(event.targetValue()).isEqualTo(NEW_TARGET_VALUE);
    assertThat(event.measurementMethod()).isEqualTo(NEW_MEASUREMENT_METHOD);
    assertThat(event.measurementFrequency()).isEqualTo(NEW_MEASUREMENT_FREQUENCY);
    assertThat(event.updatedBy()).isEqualTo(PO_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した更新日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.updatedAt())
        .isCloseTo(dateTime(rowInDb(), "updated_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("未達成（終端状態でない）の指標は200で更新でき、状態は未達成のまま（U1・U2）")
  void shouldUpdateNotAchievedMetric() throws Exception {
    setStatusInDb("NOT_ACHIEVED");

    MvcResult result = put(newValuesBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(number(row, "target_value")).isEqualTo(NEW_TARGET_VALUE);
    assertThat(row.get("status")).isEqualTo("NOT_ACHIEVED");
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  // ---- 入力エラー（代替フロー4a・制約1・制約2、数値でないID） ----

  @Test
  @DisplayName("測定方法が空白だけのとき、400となり行は変わらずイベントも発行されない（制約1）")
  void shouldRejectBlankMeasurementMethod() throws Exception {
    MvcResult result =
        put(body(PO_ID, String.valueOf(NEW_TARGET_VALUE), "   ", NEW_MEASUREMENT_FREQUENCY));

    assertRejected(result, 400);
  }

  @Test
  @DisplayName("目標値がnullのとき、400となり行は変わらずイベントも発行されない（制約1）")
  void shouldRejectNullTargetValue() throws Exception {
    MvcResult result =
        put(body(PO_ID, "null", NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY));

    assertRejected(result, 400);
  }

  @Test
  @DisplayName("測定頻度が空のとき、400となり行は変わらずイベントも発行されない（BUC-AD-05 制約1）")
  void shouldRejectEmptyMeasurementFrequency() throws Exception {
    MvcResult result =
        put(body(PO_ID, String.valueOf(NEW_TARGET_VALUE), NEW_MEASUREMENT_METHOD, ""));

    assertRejected(result, 400);
  }

  @Test
  @DisplayName("目標値が0のとき、400となり行は変わらずイベントも発行されない（制約2）")
  void shouldRejectZeroTargetValue() throws Exception {
    MvcResult result = put(body(PO_ID, "0", NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY));

    assertRejected(result, 400);
  }

  @Test
  @DisplayName("目標値が小数（1.5）のとき、400となり行は変わらずイベントも発行されない（制約2）")
  void shouldRejectFractionalTargetValue() throws Exception {
    MvcResult result =
        put(body(PO_ID, "1.5", NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY));

    assertRejected(result, 400);
  }

  @Test
  @DisplayName("計画IDが数値でないとき、400となり行は変わらずイベントも発行されない")
  void shouldRejectNonNumericReleasePlanId() throws Exception {
    MvcResult result = put("abc", String.valueOf(metricId.value()), newValuesBody(PO_ID));

    assertRejected(result, 400);
  }

  @Test
  @DisplayName("成功指標IDが数値でないとき、400となり行は変わらずイベントも発行されない")
  void shouldRejectNonNumericSuccessMetricId() throws Exception {
    MvcResult result =
        put(String.valueOf(releasePlanId.value()), "xyz", newValuesBody(PO_ID));

    assertRejected(result, 400);
  }

  // ---- 権限（PO のみ、BUC-AD-05 制約2） ----

  @Test
  @DisplayName("開発者が更新したとき、403となり行は変わらずイベントも発行されない（開発者はPOでない）")
  void shouldRejectDeveloper() throws Exception {
    assertRejected(put(newValuesBody(DEVELOPER_ID)), 403);
  }

  @Test
  @DisplayName("SMが更新したとき、403となり行は変わらずイベントも発行されない")
  void shouldRejectScrumMaster() throws Exception {
    assertRejected(put(newValuesBody(SM_ID)), 403);
  }

  @Test
  @DisplayName("チーム外の従業員が更新したとき、403となり行は変わらずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    assertRejected(put(newValuesBody(OUTSIDER_ID)), 403);
  }

  // ---- 前置条件（リリース計画・成功指標が存在すること） ----

  @Test
  @DisplayName("存在しない計画IDを指定したとき、404となり行は変わらずイベントも発行されない")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingPlanId = SnowflakeId.of(nextId++);

    MvcResult result = put(missingPlanId, metricId, newValuesBody(PO_ID));

    assertRejected(result, 404);
  }

  @Test
  @DisplayName("存在しない成功指標IDを指定したとき、404となり行は変わらずイベントも発行されない（前置条件2）")
  void shouldReturnNotFoundForMissingMetric() throws Exception {
    SnowflakeId missingMetricId = SnowflakeId.of(nextId++);

    MvcResult result = put(releasePlanId, missingMetricId, newValuesBody(PO_ID));

    assertRejected(result, 404);
  }

  @Test
  @DisplayName("別の計画に属する成功指標を指定したとき、404となり、その指標の行も対象の計画の行も変わらずイベントも発行されない")
  void shouldReturnNotFoundForMetricOfAnotherPlan() throws Exception {
    SnowflakeId anotherPlanId = createReleasePlan(productId, "1.3.0");
    SnowflakeId anotherMetricId = createDefinedMetric(anotherPlanId);

    MvcResult result = put(releasePlanId, anotherMetricId, newValuesBody(PO_ID));

    assertProblem(result, 404);
    assertRowUnchanged(rowInDb(anotherPlanId));
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 終端状態（達成）は完全に不変 ----

  @Test
  @DisplayName("達成（終端状態）の指標を更新したとき、409となり、行の項目・状態・versionは変わらずイベントも発行されない（U2）")
  void shouldRejectUpdateOfAchievedMetric() throws Exception {
    setStatusInDb("ACHIEVED");

    MvcResult result = put(newValuesBody(PO_ID));

    assertRejected(result, 409);
    assertThat(rowInDb().get("status")).isEqualTo("ACHIEVED");
  }
}
