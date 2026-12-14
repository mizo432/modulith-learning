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
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteUpdated;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノート更新（UC-AD-005）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam と保存済みのリリース計画・ドラフトのリリースノートを用意し、コマンド API（PUT）から権限の検証ポートの
 * 実装（productDiscovery 側）、release_notes の行の更新（version による楽観ロック）、EVT-AD-004（{@link ReleaseNoteUpdated}）
 * の受信までを通して確かめる。拒否した場合は行が変わらず、イベントも発行されないことを確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  UpdateReleaseNoteMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("リリースノート更新の統合テスト（UC-AD-005）")
class UpdateReleaseNoteMediumTest {

  static final List<ReleaseNoteUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReleaseNoteUpdatedRecorder releaseNoteUpdatedRecorder() {
      return new ReleaseNoteUpdatedRecorder();
    }
  }

  static class ReleaseNoteUpdatedRecorder {
    @EventListener
    void on(ReleaseNoteUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_140_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_140_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_140_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_140_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime PUBLISHED_AT = LocalDateTime.of(2026, 12, 2, 9, 0);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);

  private static final String OLD_CHANGES = "ログイン画面の表示速度を改善した";
  private static final String OLD_KNOWN_ISSUES = "Safari 16 で一覧の並び順が崩れることがある";
  private static final String OLD_UPGRADE_INSTRUCTIONS = "キャッシュを削除してから再ログインする";

  private static final String NEW_CHANGES = "検索結果の件数表示を修正した";
  private static final String NEW_KNOWN_ISSUES = "大量データの CSV 出力に時間がかかる";
  private static final String NEW_UPGRADE_INSTRUCTIONS = "設定ファイルの search.limit を見直す";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ReleaseNoteRepository releaseNoteRepository;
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
    releasePlanId = createReleasePlan(productId, TARGET_VERSION);
    createDraftReleaseNote(releasePlanId);
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("ADノート更新統合テスト用プロダクト")
                .description("UC-AD-005")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("ADノート更新統合テスト用チーム")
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

  /** PO が作成日時 CREATED_AT で作成したドラフトのリリースノートを保存し、DB に反映する。 */
  private void createDraftReleaseNote(SnowflakeId targetReleasePlanId) {
    releaseNoteRepository.saveAndFlush(
        ReleaseNote.create(
            SnowflakeId.of(nextId++),
            targetReleasePlanId,
            OLD_CHANGES,
            OLD_KNOWN_ISSUES,
            OLD_UPGRADE_INSTRUCTIONS,
            PO_ID,
            CREATED_AT));
  }

  /**
   * 対象のノートを公開済み（終端状態）にする。公開の操作は UC-AD-005 の範囲外のため DB の行を直接書き換え、サービスが DB から読み直す
   * よう永続化コンテキストを空にする。
   */
  private void publishNoteInDb() {
    jdbcTemplate.update(
        "UPDATE undecided_ag.release_notes SET status = 'PUBLISHED', published_at = ?"
            + " WHERE release_plan_id = ?",
        Timestamp.valueOf(PUBLISHED_AT),
        releasePlanId.value());
    entityManager.clear();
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

  private static String newValuesBody(SnowflakeId actorId) {
    return body(actorId, NEW_CHANGES, NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS);
  }

  private MvcResult put(String targetReleasePlanId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/release-plans/" + targetReleasePlanId + "/release-note")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の UPDATE を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult put(SnowflakeId targetReleasePlanId, String body) throws Exception {
    return put(String.valueOf(targetReleasePlanId.value()), body);
  }

  private MvcResult put(String body) throws Exception {
    return put(releasePlanId, body);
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

  private long countInDb(SnowflakeId targetReleasePlanId) {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.release_notes WHERE release_plan_id = ?",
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

  /** 行の 3 項目・version・更新日時が作成時のままであることを確かめる。 */
  private void assertRowUnchanged() {
    Map<String, Object> row = rowInDb();
    assertThat(row.get("changes")).isEqualTo(OLD_CHANGES);
    assertThat(row.get("known_issues")).isEqualTo(OLD_KNOWN_ISSUES);
    assertThat(row.get("upgrade_instructions")).isEqualTo(OLD_UPGRADE_INSTRUCTIONS);
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(CREATED_AT);
  }

  // ---- 正常系（基本フロー4〜6、後置条件） ----

  @Test
  @DisplayName("POが更新したとき、200で更新後のノートを返し、release_notesの同じ行が3項目・更新日時を新しい値にしてversion 1になる")
  void shouldUpdateRowByProductOwner() throws Exception {
    MvcResult result = put(newValuesBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId"))
        .isEqualTo(String.valueOf(releasePlanId.value()));
    assertThat(JsonPath.<Object>read(json, "$.changes")).isEqualTo(NEW_CHANGES);
    assertThat(JsonPath.<Object>read(json, "$.knownIssues")).isEqualTo(NEW_KNOWN_ISSUES);
    assertThat(JsonPath.<Object>read(json, "$.upgradeInstructions"))
        .isEqualTo(NEW_UPGRADE_INSTRUCTIONS);
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DRAFT");

    assertThat(countInDb(releasePlanId)).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("changes")).isEqualTo(NEW_CHANGES);
    assertThat(row.get("known_issues")).isEqualTo(NEW_KNOWN_ISSUES);
    assertThat(row.get("upgrade_instructions")).isEqualTo(NEW_UPGRADE_INSTRUCTIONS);
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "updated_at")).isAfter(CREATED_AT);
  }

  @Test
  @DisplayName("開発者が更新しても、計画ID・状態（ドラフト）・公開日時・作成者（PO）・作成日時は変わらない（更新できる項目は3つだけ）")
  void shouldKeepNonEditableColumns() throws Exception {
    MvcResult result = put(newValuesBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(number(row, "release_plan_id")).isEqualTo(releasePlanId.value());
    assertThat(row.get("status")).isEqualTo("DRAFT");
    assertThat(row.get("published_at")).isNull();
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(dateTime(row, "created_at")).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("更新したとき、ReleaseNoteUpdated（EVT-AD-004）が1回発行され、応答のノートID・計画ID・プロダクトID・リリース名・対象バージョン・更新後の値・更新者POを持つ（後置条件）")
  void shouldPublishReleaseNoteUpdatedOnce() throws Exception {
    MvcResult result = put(newValuesBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ReleaseNoteUpdated event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.releaseNoteId().value())).isEqualTo(responseId);
    assertThat(event.releasePlanId()).isEqualTo(releasePlanId);
    assertThat(event.productId()).isEqualTo(productId);
    assertThat(event.releaseName()).isEqualTo(RELEASE_NAME);
    assertThat(event.targetVersion()).isEqualTo(TARGET_VERSION);
    assertThat(event.changes()).isEqualTo(NEW_CHANGES);
    assertThat(event.knownIssues()).isEqualTo(NEW_KNOWN_ISSUES);
    assertThat(event.upgradeInstructions()).isEqualTo(NEW_UPGRADE_INSTRUCTIONS);
    assertThat(event.updatedBy()).isEqualTo(PO_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した更新日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.updatedAt())
        .isCloseTo(dateTime(rowInDb(), "updated_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("開発者（PO・SMでないメンバー）も更新でき、イベントの更新者は開発者になる（ACT-04）")
  void shouldAllowDeveloper() throws Exception {
    MvcResult result = put(newValuesBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(rowInDb().get("changes")).isEqualTo(NEW_CHANGES);
    assertThat(RECORDED_EVENTS)
        .singleElement()
        .satisfies(event -> assertThat(event.updatedBy()).isEqualTo(DEVELOPER_ID));
  }

  @Test
  @DisplayName("既知の問題・アップグレード手順を省略して更新したとき、既存の値は消えてNULLになる（任意項目、全置換）")
  void shouldClearOptionalFieldsWhenOmitted() throws Exception {
    MvcResult result = put(body(PO_ID, NEW_CHANGES, null, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("known_issues")).isNull();
    assertThat(row.get("upgrade_instructions")).isNull();
  }

  @Test
  @DisplayName("変更内容が最大文字数ちょうどのとき、200で更新され、そのまま保存される（UC 制約2、ADR-002）")
  void shouldStoreMaxLengthChanges() throws Exception {
    String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH);

    MvcResult result = put(body(PO_ID, changes, null, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(rowInDb().get("changes")).isEqualTo(changes);
  }

  // ---- 入力エラー（代替フロー4a・制約1・制約2、数値でないID） ----

  @Test
  @DisplayName("変更内容が空白だけのとき、400となり行は変わらずイベントも発行されない（制約1）")
  void shouldRejectBlankChanges() throws Exception {
    MvcResult result = put(body(PO_ID, "   ", NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS));

    assertProblem(result, 400);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("変更内容が最大文字数を1文字超えるとき、400となり行は変わらずイベントも発行されない（制約2）")
  void shouldRejectTooLongChanges() throws Exception {
    String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH + 1);

    MvcResult result = put(body(PO_ID, changes, null, null));

    assertProblem(result, 400);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("計画IDが数値でないとき、400となり行は変わらずイベントも発行されない")
  void shouldRejectNonNumericReleasePlanId() throws Exception {
    MvcResult result = put("abc", newValuesBody(PO_ID));

    assertProblem(result, 400);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 権限（ACT-02・ACT-04 のみ、BUC-AD-02 制約2） ----

  @Test
  @DisplayName("SMが更新したとき、403となり行は変わらずイベントも発行されない")
  void shouldRejectScrumMaster() throws Exception {
    MvcResult result = put(newValuesBody(SM_ID));

    assertProblem(result, 403);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("チーム外の従業員が更新したとき、403となり行は変わらずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    MvcResult result = put(newValuesBody(OUTSIDER_ID));

    assertProblem(result, 403);
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（リリース計画・リリースノートが存在すること） ----

  @Test
  @DisplayName("存在しない計画IDに更新したとき、404となり行は変わらずイベントも発行されない")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = put(missingId, newValuesBody(PO_ID));

    assertProblem(result, 404);
    assertThat(countInDb(missingId)).isZero();
    assertRowUnchanged();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("計画は存在するがリリースノートがないとき、404となり、ノートは作られずイベントも発行されない")
  void shouldReturnNotFoundForPlanWithoutNote() throws Exception {
    SnowflakeId planWithoutNoteId = createReleasePlan(productId, "1.3.0");

    MvcResult result = put(planWithoutNoteId, newValuesBody(PO_ID));

    assertProblem(result, 404);
    assertThat(countInDb(planWithoutNoteId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 終端状態（公開）は完全に不変 ----

  @Test
  @DisplayName("公開済み（終端状態）のノートを更新したとき、409となり、行の項目・状態・公開日時・versionは変わらずイベントも発行されない")
  void shouldRejectUpdateOfPublishedNote() throws Exception {
    publishNoteInDb();

    MvcResult result = put(newValuesBody(PO_ID));

    assertProblem(result, 409);
    assertRowUnchanged();
    Map<String, Object> row = rowInDb();
    assertThat(row.get("status")).isEqualTo("PUBLISHED");
    assertThat(dateTime(row, "published_at")).isEqualTo(PUBLISHED_AT);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
