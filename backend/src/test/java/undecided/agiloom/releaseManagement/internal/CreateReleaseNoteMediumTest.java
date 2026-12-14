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
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteCreated;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノート作成（UC-AD-004）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam と保存済みのリリース計画を用意し、コマンド API（POST）から権限の検証ポートの実装
 * （productDiscovery 側）、計画ごとに 1 つの単一性、release_notes の行の登録、EVT-AD-003（{@link ReleaseNoteCreated}）の受信
 * までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  CreateReleaseNoteMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("リリースノート作成の統合テスト（UC-AD-004）")
class CreateReleaseNoteMediumTest {

  static final List<ReleaseNoteCreated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReleaseNoteCreatedRecorder releaseNoteCreatedRecorder() {
      return new ReleaseNoteCreatedRecorder();
    }
  }

  static class ReleaseNoteCreatedRecorder {
    @EventListener
    void on(ReleaseNoteCreated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_130_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_130_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_130_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_130_999L);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);

  private static final String CHANGES = "ログイン画面の表示速度を改善した";
  private static final String KNOWN_ISSUES = "Safari 16 で一覧の並び順が崩れることがある";
  private static final String UPGRADE_INSTRUCTIONS = "キャッシュを削除してから再ログインする";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ReleaseNoteRepository releaseNoteRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_300_000L;

  private SnowflakeId productId;
  private SnowflakeId releasePlanId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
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
                .name("ADノート統合テスト用プロダクト")
                .description("UC-AD-004")
                .status(ProductStatus.ACTIVE)
                .createdAt(PLAN_CREATED_AT)
                .updatedAt(PLAN_CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("ADノート統合テスト用チーム")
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
  private SnowflakeId createReleasePlan(SnowflakeId targetProductId) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    entityManager.persist(
        ReleasePlan.plan(
            id,
            targetProductId,
            RELEASE_NAME,
            TARGET_VERSION,
            PLANNED_DATE,
            null,
            PO_ID,
            PLAN_CREATED_AT));
    entityManager.flush();
    return id;
  }

  private static String body(
      SnowflakeId actorId,
      String changes,
      @Nullable String knownIssues,
      @Nullable String upgradeInstructions) {
    StringBuilder json =
        new StringBuilder(
            "{\"actorEmployeeId\":\"%d\",\"changes\":\"%s\"".formatted(actorId.value(), changes));
    if (knownIssues != null) {
      json.append(",\"knownIssues\":\"%s\"".formatted(knownIssues));
    }
    if (upgradeInstructions != null) {
      json.append(",\"upgradeInstructions\":\"%s\"".formatted(upgradeInstructions));
    }
    return json.append("}").toString();
  }

  private static String validBody(SnowflakeId actorId) {
    return body(actorId, CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);
  }

  private MvcResult post(SnowflakeId targetReleasePlanId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/release-plans/" + targetReleasePlanId.value() + "/release-note")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(String body) throws Exception {
    return post(releasePlanId, body);
  }

  /**
   * 対象の計画のリリースノートの行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * リリース計画 ID で行を特定する。
   */
  private Map<String, Object> rowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT release_plan_id, changes, known_issues, upgrade_instructions, status,"
            + " published_at, created_by, version, created_at, updated_at"
            + " FROM undecided_ag.release_notes WHERE release_plan_id = ?",
        releasePlanId.value());
  }

  private long countInDb() {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.release_notes WHERE release_plan_id = ?",
            Long.class,
            releasePlanId.value()));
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

  // ---- 正常系（基本フロー3〜5、後置条件） ----

  @Test
  @DisplayName("POが作成したとき、201でドラフトのノートを返し、release_notesに入力内容・ドラフト・公開日時なし・作成者PO・version 0の行が1件登録される")
  void shouldCreateRowByProductOwner() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId"))
        .isEqualTo(String.valueOf(releasePlanId.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DRAFT");

    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("changes")).isEqualTo(CHANGES);
    assertThat(row.get("known_issues")).isEqualTo(KNOWN_ISSUES);
    assertThat(row.get("upgrade_instructions")).isEqualTo(UPGRADE_INSTRUCTIONS);
    assertThat(row.get("status")).isEqualTo("DRAFT");
    assertThat(row.get("published_at")).isNull();
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
  }

  @Test
  @DisplayName("作成したとき、ReleaseNoteCreated（EVT-AD-003）が1回発行され、応答のノートID・計画ID・計画のプロダクトID・リリース名・対象バージョン・入力内容・作成者POを持つ（後置条件）")
  void shouldPublishReleaseNoteCreatedOnce() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ReleaseNoteCreated event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.releaseNoteId().value())).isEqualTo(responseId);
    assertThat(event.releasePlanId()).isEqualTo(releasePlanId);
    assertThat(event.productId()).isEqualTo(productId);
    assertThat(event.releaseName()).isEqualTo(RELEASE_NAME);
    assertThat(event.targetVersion()).isEqualTo(TARGET_VERSION);
    assertThat(event.changes()).isEqualTo(CHANGES);
    assertThat(event.knownIssues()).isEqualTo(KNOWN_ISSUES);
    assertThat(event.upgradeInstructions()).isEqualTo(UPGRADE_INSTRUCTIONS);
    assertThat(event.createdBy()).isEqualTo(PO_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した作成日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.createdAt())
        .isCloseTo(dateTime(rowInDb(), "created_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("開発者（PO・SMでないメンバー）も作成でき、作成者は開発者になる（ACT-04）")
  void shouldAllowDeveloper() throws Exception {
    MvcResult result = post(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(number(rowInDb(), "created_by")).isEqualTo(DEVELOPER_ID.value());
    assertThat(RECORDED_EVENTS)
        .singleElement()
        .satisfies(event -> assertThat(event.createdBy()).isEqualTo(DEVELOPER_ID));
  }

  @Test
  @DisplayName("既知の問題・アップグレード手順を省略したとき、201で作成され、その列はNULLになる（任意項目）")
  void shouldStoreNullForOmittedOptionalFields() throws Exception {
    MvcResult result = post(body(PO_ID, CHANGES, null, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("known_issues")).isNull();
    assertThat(row.get("upgrade_instructions")).isNull();
  }

  @Test
  @DisplayName("変更内容が最大文字数ちょうどのとき、201で作成され、そのまま保存される（UC 制約2、ADR-002）")
  void shouldStoreMaxLengthChanges() throws Exception {
    String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH);

    MvcResult result = post(body(PO_ID, changes, null, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowInDb().get("changes")).isEqualTo(changes);
  }

  // ---- 入力エラー（代替フロー3a・制約1・制約2） ----

  @Test
  @DisplayName("変更内容が空白だけのとき、400となり行は登録されずイベントも発行されない（制約1）")
  void shouldRejectBlankChanges() throws Exception {
    MvcResult result = post(body(PO_ID, "   ", KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

    assertProblem(result, 400);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("変更内容が最大文字数を1文字超えるとき、400となり行は登録されずイベントも発行されない（制約2）")
  void shouldRejectTooLongChanges() throws Exception {
    String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH + 1);

    MvcResult result = post(body(PO_ID, changes, null, null));

    assertProblem(result, 400);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 権限（ACT-02・ACT-04 のみ、BUC-AD-02 制約2） ----

  @Test
  @DisplayName("SMが作成したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectScrumMaster() throws Exception {
    MvcResult result = post(validBody(SM_ID));

    assertProblem(result, 403);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("チーム外の従業員が作成したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    MvcResult result = post(validBody(OUTSIDER_ID));

    assertProblem(result, 403);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（リリース計画が存在すること） ----

  @Test
  @DisplayName("存在しない計画IDに作成したとき、404となり行は登録されずイベントも発行されない")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = post(missingId, validBody(PO_ID));

    assertProblem(result, 404);
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM undecided_ag.release_notes WHERE release_plan_id = ?",
                Long.class,
                missingId.value()))
        .isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 単一性（INF-AD-02: 1 リリースにリリースノートは 1 つ） ----

  @Test
  @DisplayName("同じ計画に2回目の作成をしたとき、409となり、行は1件のまま最初の内容が残り、イベントは最初の1回だけ")
  void shouldRejectSecondReleaseNoteForSamePlan() throws Exception {
    post(validBody(PO_ID));

    MvcResult second = post(body(DEVELOPER_ID, "別の変更内容", null, null));

    assertProblem(second, 409);
    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("changes")).isEqualTo(CHANGES);
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("事前の存在確認をすり抜けて同じ計画に2件目を保存しようとしても、一意制約で拒否される（同時の作成への備え）")
  void shouldRejectSecondRowByUniqueConstraint() {
    releaseNoteRepository.saveAndFlush(
        ReleaseNote.create(
            SnowflakeId.of(nextId++),
            releasePlanId,
            CHANGES,
            null,
            null,
            PO_ID,
            PLAN_CREATED_AT));

    assertThatThrownBy(
            () ->
                releaseNoteRepository.saveAndFlush(
                    ReleaseNote.create(
                        SnowflakeId.of(nextId++),
                        releasePlanId,
                        "別の変更内容",
                        null,
                        null,
                        DEVELOPER_ID,
                        PLAN_CREATED_AT)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
