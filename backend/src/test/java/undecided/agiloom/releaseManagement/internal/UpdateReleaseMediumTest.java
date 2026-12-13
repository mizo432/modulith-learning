package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Date;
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
import undecided.agiloom.releaseManagement.spi.ReleaseUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース更新（UC-AD-002）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam と保存済みのリリース計画を用意し、コマンド API（PUT）から権限の検証ポートの実装
 * （productDiscovery 側）、自分以外との重複判定、releases の行の更新（version による楽観ロック）、EVT-AD-002
 * （{@link ReleaseUpdated}）の受信までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, UpdateReleaseMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("リリース更新の統合テスト（UC-AD-002）")
class UpdateReleaseMediumTest {

  static final List<ReleaseUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReleaseUpdatedRecorder releaseUpdatedRecorder() {
      return new ReleaseUpdatedRecorder();
    }
  }

  static class ReleaseUpdatedRecorder {
    @EventListener
    void on(ReleaseUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_120_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_120_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_120_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_120_999L);
  // 更新日時が作成日時から変わったことを判別できるよう、作成日時は過去に固定する
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String OLD_NAME = "2027年1月リリース";
  private static final String OLD_TARGET_VERSION = "1.2.0";
  private static final LocalDate OLD_PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final String OLD_DEPENDENCIES = "認証基盤 2.0 のリリース後に実施する";

  private static final String NEW_NAME = "2027年2月リリース";
  private static final String NEW_TARGET_VERSION = "1.3.0";
  private static final LocalDate NEW_PLANNED_DATE = LocalDate.of(2027, 2, 20);
  private static final String NEW_DEPENDENCIES = "決済基盤 3.1 のリリース後に実施する";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_200_000L;

  private SnowflakeId productId;
  private SnowflakeId releasePlanId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    productId = createProductWithTeam();
    releasePlanId = createReleasePlan(productId, OLD_NAME, OLD_TARGET_VERSION, PO_ID);
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("AD更新統合テスト用プロダクト")
                .description("UC-AD-002")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("AD更新統合テスト用チーム")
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

  /** 計画中のリリース計画を作成日時 CREATED_AT で保存し、DB に反映する。 */
  private SnowflakeId createReleasePlan(
      SnowflakeId targetProductId, String name, String targetVersion, SnowflakeId createdBy) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    entityManager.persist(
        ReleasePlan.plan(
            id,
            targetProductId,
            name,
            targetVersion,
            OLD_PLANNED_DATE,
            OLD_DEPENDENCIES,
            createdBy,
            CREATED_AT));
    entityManager.flush();
    return id;
  }

  private static String body(
      SnowflakeId actorId,
      String name,
      String targetVersion,
      LocalDate plannedDate,
      @Nullable String dependencies) {
    String json =
        "{\"actorEmployeeId\":\"%d\",\"name\":\"%s\",\"targetVersion\":\"%s\",\"plannedDate\":\"%s\""
            .formatted(actorId.value(), name, targetVersion, plannedDate);
    return dependencies == null
        ? json + "}"
        : json + ",\"dependencies\":\"%s\"}".formatted(dependencies);
  }

  private static String newValuesBody(SnowflakeId actorId) {
    return body(actorId, NEW_NAME, NEW_TARGET_VERSION, NEW_PLANNED_DATE, NEW_DEPENDENCIES);
  }

  private MvcResult put(SnowflakeId targetReleasePlanId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put("/api/v1/release-plans/" + targetReleasePlanId.value())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の UPDATE を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult put(String body) throws Exception {
    return put(releasePlanId, body);
  }

  /**
   * 更新対象の計画の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * プロダクトと作成者（更新対象だけを PO が作成する）で行を特定する。
   */
  private Map<String, Object> rowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT product_id, name, target_version, planned_date, dependencies, status, version,"
            + " created_by, created_at, updated_at FROM undecided_ag.releases"
            + " WHERE product_id = ? AND created_by = ?",
        productId.value(),
        PO_ID.value());
  }

  private long countInDb() {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.releases WHERE product_id = ?",
            Long.class,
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

  private void assertRowUnchanged() {
    Map<String, Object> row = rowInDb();
    assertThat(row.get("name")).isEqualTo(OLD_NAME);
    assertThat(row.get("target_version")).isEqualTo(OLD_TARGET_VERSION);
    assertThat(row.get("planned_date")).isEqualTo(Date.valueOf(OLD_PLANNED_DATE));
    assertThat(row.get("dependencies")).isEqualTo(OLD_DEPENDENCIES);
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(CREATED_AT);
  }

  // ---- 正常系（基本フロー4〜6、後置条件） ----

  @Test
  @DisplayName("POが更新したとき、200で更新後の計画を返し、releasesの同じ行がリリース名・対象バージョン・計画日付・依存関係・更新日時を新しい値にしてversion 1になる")
  void shouldUpdateRowByProductOwner() throws Exception {
    MvcResult result = put(newValuesBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id"))
        .isEqualTo(String.valueOf(releasePlanId.value()));
    assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo(NEW_NAME);
    assertThat(JsonPath.<Object>read(json, "$.targetVersion")).isEqualTo(NEW_TARGET_VERSION);
    assertThat(JsonPath.<Object>read(json, "$.plannedDate")).isEqualTo("2027-02-20");
    assertThat(JsonPath.<Object>read(json, "$.dependencies")).isEqualTo(NEW_DEPENDENCIES);

    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("name")).isEqualTo(NEW_NAME);
    assertThat(row.get("target_version")).isEqualTo(NEW_TARGET_VERSION);
    assertThat(row.get("planned_date")).isEqualTo(Date.valueOf(NEW_PLANNED_DATE));
    assertThat(row.get("dependencies")).isEqualTo(NEW_DEPENDENCIES);
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "updated_at")).isAfter(CREATED_AT);
  }

  @Test
  @DisplayName("更新しても、プロダクトID・状態・作成者・作成日時は変わらない（更新可能項目はリリース対象・日付・依存関係のみ）")
  void shouldKeepNonEditableColumns() throws Exception {
    put(newValuesBody(DEVELOPER_ID));

    Map<String, Object> row = rowInDb();
    assertThat(number(row, "product_id")).isEqualTo(productId.value());
    assertThat(row.get("status")).isEqualTo("PLANNED");
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(dateTime(row, "created_at")).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("更新したとき、ReleaseUpdated（EVT-AD-002）が1回発行され、計画ID・プロダクトID・更新後の値・更新者POを持つ（後置条件）")
  void shouldPublishReleaseUpdatedOnce() throws Exception {
    put(newValuesBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ReleaseUpdated event = RECORDED_EVENTS.get(0);
    assertThat(event.releasePlanId()).isEqualTo(releasePlanId);
    assertThat(event.productId()).isEqualTo(productId);
    assertThat(event.name()).isEqualTo(NEW_NAME);
    assertThat(event.targetVersion()).isEqualTo(NEW_TARGET_VERSION);
    assertThat(event.plannedDate()).isEqualTo(NEW_PLANNED_DATE);
    assertThat(event.dependencies()).isEqualTo(NEW_DEPENDENCIES);
    assertThat(event.updatedBy()).isEqualTo(PO_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した更新日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.updatedAt())
        .isCloseTo(dateTime(rowInDb(), "updated_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("開発者（PO・SMでないメンバー）も更新でき、更新者は開発者になる（ACT-04）")
  void shouldAllowDeveloper() throws Exception {
    MvcResult result = put(newValuesBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(rowInDb().get("name")).isEqualTo(NEW_NAME);
    assertThat(RECORDED_EVENTS).singleElement()
        .satisfies(event -> assertThat(event.updatedBy()).isEqualTo(DEVELOPER_ID));
  }

  @Test
  @DisplayName("リリース名・対象バージョンを変えずに計画日付だけ変えても、自分自身とは重複にならず200で更新できる")
  void shouldUpdateDateOnlyWithoutConflictingWithItself() throws Exception {
    MvcResult result =
        put(body(PO_ID, OLD_NAME, OLD_TARGET_VERSION, NEW_PLANNED_DATE, OLD_DEPENDENCIES));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("planned_date")).isEqualTo(Date.valueOf(NEW_PLANNED_DATE));
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("依存関係を省略して更新したとき、既存の依存関係は消えてNULLになる（依存関係は任意、全置換）")
  void shouldClearDependenciesWhenOmitted() throws Exception {
    MvcResult result = put(body(PO_ID, NEW_NAME, NEW_TARGET_VERSION, NEW_PLANNED_DATE, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(rowInDb().get("dependencies")).isNull();
  }

  @Test
  @DisplayName("別のプロダクトに同じリリース名・対象バージョンの計画があっても、200で更新できる（重複はプロダクト単位で判定する）")
  void shouldAllowSameNameAndVersionAsPlanInAnotherProduct() throws Exception {
    SnowflakeId anotherProductId = createProductWithTeam();
    createReleasePlan(anotherProductId, NEW_NAME, NEW_TARGET_VERSION, PO_ID);

    MvcResult result = put(newValuesBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(rowInDb().get("name")).isEqualTo(NEW_NAME);
  }

  // ---- 権限（ACT-02・ACT-04 のみ） ----

  @Test
  @DisplayName("SMが更新したとき、403となり行は更新されずイベントも発行されない")
  void shouldRejectScrumMaster() throws Exception {
    MvcResult result = put(newValuesBody(SM_ID));

    assertProblem(result, 403);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("チーム外の従業員が更新したとき、403となり行は更新されずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    MvcResult result = put(newValuesBody(OUTSIDER_ID));

    assertProblem(result, 403);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（リリース計画が存在すること） ----

  @Test
  @DisplayName("存在しない計画IDを更新したとき、404となり計画は作られずイベントも発行されない")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = put(missingId, newValuesBody(PO_ID));

    assertProblem(result, 404);
    assertThat(countInDb()).isEqualTo(1);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 重複（INF-AD-01 同一性・単一性） ----

  @Test
  @DisplayName("同じプロダクトの別の計画と同じリリース名・対象バージョンに更新したとき、409となり行は更新されずイベントも発行されない")
  void shouldRejectDuplicateWithAnotherPlan() throws Exception {
    createReleasePlan(productId, NEW_NAME, NEW_TARGET_VERSION, DEVELOPER_ID);

    MvcResult result = put(newValuesBody(PO_ID));

    assertProblem(result, 409);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
