package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import org.hibernate.exception.ConstraintViolationException;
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
import undecided.agiloom.releaseManagement.spi.ReleasePlanned;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース計画（UC-AD-001）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam を保存し、コマンド API から権限の検証ポートの実装（productDiscovery 側）、releases への保存、
 * EVT-AD-001（{@link ReleasePlanned}）の受信、照会 API までを通して確かめる。
 *
 * <p>テストのスキーマは Hibernate が生成する（application-test.yml の create-drop）。そのため、最大文字数ちょうどの保存は
 * エンティティの列定義が定数の桁を持つことの確認になり、Flyway スクリプトの内容は ReleasePlanMigrationTest で確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, PlanReleaseMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("リリース計画の統合テスト（UC-AD-001）")
class PlanReleaseMediumTest {

  static final List<ReleasePlanned> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReleasePlannedRecorder releasePlannedRecorder() {
      return new ReleasePlannedRecorder();
    }
  }

  static class ReleasePlannedRecorder {
    @EventListener
    void on(ReleasePlanned event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_110_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_110_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_110_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_110_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final String DEPENDENCIES = "認証基盤 2.0 のリリース後に実施する";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_100_000L;

  private SnowflakeId productId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    productId = createProductWithTeam();
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("AD統合テスト用プロダクト")
                .description("UC-AD-001")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("AD統合テスト用チーム")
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

  private static String body(
      SnowflakeId actorId, String name, String targetVersion, @Nullable String dependencies) {
    String json =
        "{\"actorEmployeeId\":\"%d\",\"name\":\"%s\",\"targetVersion\":\"%s\",\"plannedDate\":\"%s\""
            .formatted(actorId.value(), name, targetVersion, PLANNED_DATE);
    return dependencies == null
        ? json + "}"
        : json + ",\"dependencies\":\"%s\"}".formatted(dependencies);
  }

  private static String validBody(SnowflakeId actorId) {
    return body(actorId, NAME, TARGET_VERSION, DEPENDENCIES);
  }

  private MvcResult post(SnowflakeId targetProductId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/products/" + targetProductId.value() + "/release-plans")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(String body) throws Exception {
    return post(productId, body);
  }

  private static String responseId(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
  }

  private List<Map<String, Object>> rowsInDb(SnowflakeId targetProductId) {
    return jdbcTemplate.queryForList(
        "SELECT name, target_version, planned_date, dependencies, status, version, created_by,"
            + " created_at, updated_at FROM undecided_ag.releases WHERE product_id = ?"
            + " ORDER BY target_version",
        targetProductId.value());
  }

  private List<Map<String, Object>> rowsInDb() {
    return rowsInDb(productId);
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  // ---- 正常系（基本フロー3〜5、後置条件） ----

  @Test
  @DisplayName("POが計画したとき、201で返した計画がreleasesに計画中・version 0・作成者POで保存される（C1・C7・C9）")
  void shouldPersistReleasePlanPlannedByProductOwner() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    List<Map<String, Object>> rows = rowsInDb();
    assertThat(rows).hasSize(1);
    Map<String, Object> row = rows.get(0);
    assertThat(row.get("name")).isEqualTo(NAME);
    assertThat(row.get("target_version")).isEqualTo(TARGET_VERSION);
    assertThat(row.get("planned_date")).isEqualTo(Date.valueOf(PLANNED_DATE));
    assertThat(row.get("dependencies")).isEqualTo(DEPENDENCIES);
    assertThat(row.get("status")).isEqualTo("PLANNED");
    assertThat(number(row, "version")).isZero();
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(row.get("created_at")).isNotNull().isEqualTo(row.get("updated_at"));
  }

  @Test
  @DisplayName("計画したとき、ReleasePlanned（EVT-AD-001）が1回発行され、応答の計画IDと作成者POを持つ（C5）")
  void shouldPublishReleasePlannedOnce() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ReleasePlanned event = RECORDED_EVENTS.get(0);
    assertThat(String.valueOf(event.releasePlanId().value())).isEqualTo(responseId(result));
    assertThat(event.name()).isEqualTo(NAME);
    assertThat(event.targetVersion()).isEqualTo(TARGET_VERSION);
    assertThat(event.plannedDate()).isEqualTo(PLANNED_DATE);
    assertThat(event.dependencies()).isEqualTo(DEPENDENCIES);
    assertThat(event.createdBy()).isEqualTo(PO_ID);
    assertThat(event.createdAt()).isNotNull();
  }

  @Test
  @DisplayName("作成した計画をIDで照会すると、200で同じ内容が返る（C7）")
  void shouldReturnCreatedPlanById() throws Exception {
    String id = responseId(post(validBody(PO_ID)));

    MvcResult result =
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/release-plans/" + id)).andReturn();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(id);
    assertThat(JsonPath.<Object>read(json, "$.productId"))
        .isEqualTo(String.valueOf(productId.value()));
    assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo(NAME);
    assertThat(JsonPath.<Object>read(json, "$.targetVersion")).isEqualTo(TARGET_VERSION);
    assertThat(JsonPath.<Object>read(json, "$.plannedDate")).isEqualTo("2027-01-15");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("PLANNED");
    assertThat(JsonPath.<Object>read(json, "$.createdBy"))
        .isEqualTo(String.valueOf(PO_ID.value()));
  }

  @Test
  @DisplayName("開発者（PO・SMでないメンバー）も計画でき、作成者は開発者になる（ACT-04、C6）")
  void shouldAllowDeveloper() throws Exception {
    MvcResult result = post(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowsInDb()).singleElement()
        .satisfies(row -> assertThat(number(row, "created_by")).isEqualTo(DEVELOPER_ID.value()));
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("依存関係を省略して計画したとき、依存関係はNULLで保存される（依存関係は任意）")
  void shouldPersistNullDependenciesWhenOmitted() throws Exception {
    MvcResult result = post(body(PO_ID, NAME, TARGET_VERSION, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowsInDb()).singleElement()
        .satisfies(row -> assertThat(row.get("dependencies")).isNull());
  }

  @Test
  @DisplayName("リリース名・対象バージョン・依存関係が最大文字数ちょうどのとき、そのまま保存される（C3、DBの列が定数の桁を持つ）")
  void shouldPersistMaxLengthValues() throws Exception {
    String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH);
    String targetVersion = "い".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH);
    String dependencies = "う".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH);

    MvcResult result = post(body(PO_ID, name, targetVersion, dependencies));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowsInDb()).singleElement()
        .satisfies(
            row -> {
              assertThat(row.get("name")).isEqualTo(name);
              assertThat(row.get("target_version")).isEqualTo(targetVersion);
              assertThat(row.get("dependencies")).isEqualTo(dependencies);
            });
  }

  // ---- 権限（ACT-02・ACT-04 のみ） ----

  @Test
  @DisplayName("SMが計画したとき、403となり保存もイベント発行もされない（C6）")
  void shouldRejectScrumMaster() throws Exception {
    MvcResult result = post(validBody(SM_ID));

    assertProblem(result, 403);
    assertThat(rowsInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("チーム外の従業員が計画したとき、403となり保存もイベント発行もされない（C6）")
  void shouldRejectOutsider() throws Exception {
    MvcResult result = post(validBody(OUTSIDER_ID));

    assertProblem(result, 403);
    assertThat(rowsInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 入力エラー（代替フロー3a） ----

  @Test
  @DisplayName("リリース名が未入力のとき、400となり保存もイベント発行もされない（C2）")
  void shouldRejectMissingName() throws Exception {
    MvcResult result =
        post(
            """
            {"actorEmployeeId":"%d","targetVersion":"%s","plannedDate":"%s"}
            """
                .formatted(PO_ID.value(), TARGET_VERSION, PLANNED_DATE));

    assertProblem(result, 400);
    assertThat(rowsInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 重複（INF-AD-01 同一性・単一性、計画D9） ----

  @Test
  @DisplayName("同じプロダクトで同じリリース名・対象バージョンを2回計画したとき、2回目は409となり、計画とイベントは1件のまま（C4）")
  void shouldRejectDuplicatePlan() throws Exception {
    post(validBody(PO_ID));

    MvcResult second = post(validBody(DEVELOPER_ID));

    assertProblem(second, 409);
    assertThat(rowsInDb()).hasSize(1);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("同じリリース名でも対象バージョンが違えば、別の計画として登録できる（同一性はリリース名と対象バージョンの組）")
  void shouldAllowSameNameWithDifferentTargetVersion() throws Exception {
    post(validBody(PO_ID));

    MvcResult second = post(body(PO_ID, NAME, "1.3.0", DEPENDENCIES));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowsInDb()).extracting(row -> row.get("target_version"))
        .containsExactly("1.2.0", "1.3.0");
  }

  @Test
  @DisplayName("別のプロダクトでは、同じリリース名・対象バージョンでも登録できる（重複はプロダクト単位で判定する、計画D9）")
  void shouldAllowSameNameAndVersionInAnotherProduct() throws Exception {
    post(validBody(PO_ID));
    SnowflakeId anotherProductId = createProductWithTeam();

    MvcResult second = post(anotherProductId, validBody(PO_ID));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowsInDb()).hasSize(1);
    assertThat(rowsInDb(anotherProductId)).hasSize(1);
  }

  @Test
  @DisplayName("アプリの事前確認を経ずに同じ組の2行目を書き込むと、DBの一意制約で拒否される（同時登録の最後の防御、C4）")
  void shouldRejectDuplicateRowByUniqueConstraint() throws Exception {
    post(validBody(PO_ID));

    // サービスの事前確認を通さずに 2 行目を直接永続化する。
    // 一意制約違反の後はトランザクションが中断されるため、このテストの最後の操作にする
    entityManager.persist(
        ReleasePlan.plan(
            SnowflakeId.of(nextId++),
            productId,
            NAME,
            TARGET_VERSION,
            PLANNED_DATE,
            null,
            DEVELOPER_ID,
            CREATED_AT));
    assertThatThrownBy(() -> entityManager.flush())
        .isInstanceOf(ConstraintViolationException.class);
  }
}
