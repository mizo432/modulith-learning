package undecided.agiloom.qualityVerification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done の更新（UC-QL-002 Definition of Doneを更新する）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam を用意し、定義 API（POST、UC-QL-001）で DoD を定義した後、更新 API（PUT）から、チーム単位の SM・開発者の
 * 判定ポートの実装（productDiscovery 側の QualityVerificationRoleCheckImpl）、DoD があること、definitions_of_done の行の更新（version
 * による楽観ロック）と definition_of_done_criteria の行の入れ替え（旧項目の削除）、EVT-QL-002（{@link DefinitionOfDoneUpdated}）の受信と
 * イベント発行ログ（event_publication）への保存までを通して確かめる（docs/plans/issue-1034-plan.md D1〜D11）。テストの準備のためだけに
 * 他モジュールのリポジトリとエンティティを使う（DefineDefinitionOfDoneMediumTest と同じ方法）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  UpdateDefinitionOfDoneMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("Definition of Done更新の統合テスト（UC-QL-002）")
class UpdateDefinitionOfDoneMediumTest {

  static final List<DefinitionOfDoneUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    DefinitionOfDoneUpdatedRecorder definitionOfDoneUpdatedRecorder() {
      return new DefinitionOfDoneUpdatedRecorder();
    }
  }

  static class DefinitionOfDoneUpdatedRecorder {
    @EventListener
    void on(DefinitionOfDoneUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_034_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_034_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_034_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_034_999L);
  private static final SnowflakeId NONEXISTENT_TEAM_ID = SnowflakeId.of(9_999_998L);
  private static final LocalDateTime PRODUCT_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final String TITLE = "チームの完成の定義";
  private static final List<String> DEFINED_CRITERIA =
      List.of("コードレビュー済み", "単体テスト合格", "ドキュメント更新済み");
  private static final List<String> NEW_CRITERIA = List.of("結合テスト合格", "コードレビュー済み");

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 6_000_000L;

  /** PO_ID が PO、SM_ID が SM、DEVELOPER_ID が開発者で、SM が DoD を定義済みのチーム。 */
  private SnowflakeId teamId;

  /** setUp で定義した DoD の ID（応答の文字列）。 */
  private String definedId;

  @BeforeEach
  void setUp() throws Exception {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    teamId = createTeam(null);
    MvcResult defined = define(teamId);
    assertThat(defined.getResponse().getStatus()).isEqualTo(201);
    definedId = JsonPath.read(defined.getResponse().getContentAsString(), "$.id");
  }

  /**
   * プロダクトとチーム（PO・SM・開発者がそろい、PO・SM もメンバーに含む）を作り、チームの ID を返す。deletedAt を指定するとプロダクトを
   * 論理削除済みにする。
   */
  private SnowflakeId createTeam(@Nullable LocalDateTime deletedAt) {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("QL DoD更新統合テスト用プロダクト")
                .description("UC-QL-002")
                .status(ProductStatus.ACTIVE)
                .createdAt(PRODUCT_CREATED_AT)
                .updatedAt(PRODUCT_CREATED_AT)
                .deletedAt(deletedAt)
                .build());
    ScrumTeam team =
        scrumTeamRepository.save(
            ScrumTeam.builder()
                .id(SnowflakeId.of(nextId++))
                .name("QL DoD更新統合テスト用チーム")
                .businessDomain("テスト領域")
                .poEmployeeId(PO_ID)
                .poName("PO")
                .smEmployeeId(SM_ID)
                .smName("SM")
                .memberEmployeeIds(List.of(PO_ID, SM_ID, DEVELOPER_ID))
                .product(product)
                .createdAt(PRODUCT_CREATED_AT)
                .updatedAt(PRODUCT_CREATED_AT)
                .build());
    return team.getId();
  }

  private static String quoted(String value) {
    return "\"" + value + "\"";
  }

  private static String array(List<String> contents) {
    return contents.stream()
        .map(UpdateDefinitionOfDoneMediumTest::quoted)
        .collect(Collectors.joining(",", "[", "]"));
  }

  /** UC-QL-001 で、SM が DEFINED_CRITERIA の DoD を定義する。 */
  private MvcResult define(SnowflakeId targetTeamId) throws Exception {
    String body =
        "{\"actorEmployeeId\":\"%d\",\"title\":%s,\"criteria\":%s}"
            .formatted(SM_ID.value(), quoted(TITLE), array(DEFINED_CRITERIA));
    return send(
        MockMvcRequestBuilders.post(
            "/api/v1/scrum-teams/" + targetTeamId.value() + "/definition-of-done"),
        body);
  }

  private static String updateBody(SnowflakeId actorId, List<String> criteria) {
    return "{\"actorEmployeeId\":\"%d\",\"criteria\":%s}"
        .formatted(actorId.value(), array(criteria));
  }

  private static String updateBody(SnowflakeId actorId) {
    return updateBody(actorId, NEW_CRITERIA);
  }

  private MvcResult perform(MockHttpServletRequestBuilder request, String body) throws Exception {
    return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
  }

  private MvcResult send(MockHttpServletRequestBuilder request, String body) throws Exception {
    MvcResult result = perform(request, body);
    // JdbcTemplate は Hibernate の未反映の変更を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private static MockHttpServletRequestBuilder putRequest(String targetTeamId) {
    return MockMvcRequestBuilders.put("/api/v1/scrum-teams/" + targetTeamId + "/definition-of-done");
  }

  private MvcResult put(String targetTeamId, String body) throws Exception {
    return send(putRequest(targetTeamId), body);
  }

  private MvcResult put(SnowflakeId targetTeamId, String body) throws Exception {
    return put(String.valueOf(targetTeamId.value()), body);
  }

  private MvcResult put(String body) throws Exception {
    return put(teamId, body);
  }

  /**
   * チームの DoD の行を返す。テストのスキーマは Hibernate が生成するため、ID ではなくスクラムチーム ID で行を特定する
   * （DefineDefinitionOfDoneMediumTest と同じ方法）。
   */
  private List<Map<String, Object>> definitionRowsInDb(SnowflakeId targetTeamId) {
    return jdbcTemplate.queryForList(
        "SELECT title, created_by, version, created_at, updated_at"
            + " FROM undecided_ag.definitions_of_done WHERE scrum_team_id = ?",
        targetTeamId.value());
  }

  private Map<String, Object> singleDefinitionRowInDb() {
    List<Map<String, Object>> rows = definitionRowsInDb(teamId);
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  /** チームの DoD に属する完成基準の項目の行（内容・表示順）を、表示順に返す。旧項目が残っていればここに現れる。 */
  private List<Map<String, Object>> criterionRowsInDb(SnowflakeId targetTeamId) {
    return jdbcTemplate.queryForList(
        "SELECT c.content, c.display_order FROM undecided_ag.definition_of_done_criteria c"
            + " JOIN undecided_ag.definitions_of_done d ON c.definition_of_done_id = d.id"
            + " WHERE d.scrum_team_id = ? ORDER BY c.display_order",
        targetTeamId.value());
  }

  private List<String> criteriaInDb(SnowflakeId targetTeamId) {
    return criterionRowsInDb(targetTeamId).stream()
        .map(row -> (String) Objects.requireNonNull(row.get("content")))
        .toList();
  }

  /**
   * イベント発行ログ（Spring Modulith の event_publication）に保存された EVT-QL-002 の本文（シリアライズしたイベント）を、保存した順に
   * 返す。INF-QL-01 の更新履歴は、専用の監査ログではなくこの発行ログで担保する（AGENTS.md、issue-1034-plan.md D10）。
   */
  private List<String> changeHistoryInPublicationLog() {
    return jdbcTemplate.queryForList(
        "SELECT serialized_event FROM event_publication WHERE event_type = ?"
            + " ORDER BY publication_date",
        String.class,
        DefinitionOfDoneUpdated.class.getName());
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static LocalDateTime dateTime(Map<String, Object> row, String column) {
    return ((Timestamp) Objects.requireNonNull(row.get(column))).toLocalDateTime();
  }

  private static String json(MvcResult result) throws Exception {
    return result.getResponse().getContentAsString();
  }

  private static void assertProblem(MvcResult result, int status, String messageId)
      throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> problem = JsonPath.read(json(result), "$");
    assertThat(problem).containsKeys("title", "status", "detail");
    assertThat(problem).doesNotContainKeys("trace", "stackTrace", "exception");
    assertThat(problem.get("messageId")).isEqualTo(messageId);
  }

  /**
   * エラー応答で、DoD が定義したときのまま（項目 DEFINED_CRITERIA、version 0、更新日時は定義日時）で、イベントも発行ログも残らないことを
   * 確かめる。
   */
  private void assertUnchanged(MvcResult result, int status, String messageId) throws Exception {
    assertProblem(result, status, messageId);
    Map<String, Object> row = singleDefinitionRowInDb();
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
    assertThat(criteriaInDb(teamId)).containsExactlyElementsOf(DEFINED_CRITERIA);
    assertThat(RECORDED_EVENTS).isEmpty();
    assertThat(changeHistoryInPublicationLog()).isEmpty();
  }

  // ---- 正常系（基本フロー4〜6、後置条件） ----

  @Test
  @DisplayName("チームのSMが更新したとき、200を返し、definition_of_done_criteriaは入力の項目だけが入力の順（display_order 0始まり）で残り、旧項目の行は残らない")
  void shouldReplaceCriterionRowsByScrumMaster() throws Exception {
    MvcResult result = put(updateBody(SM_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(criterionRowsInDb(teamId))
        .extracting(r -> r.get("content"), r -> number(r, "display_order"))
        .containsExactly(tuple("結合テスト合格", 0L), tuple("コードレビュー済み", 1L));
    assertThat(JsonPath.<List<String>>read(json(result), "$.criteria"))
        .containsExactlyElementsOf(NEW_CRITERIA);
  }

  @Test
  @DisplayName("チームの開発者が更新したとき、200を返し、項目が入力の項目になる（ACT-04）")
  void shouldUpdateByDeveloper() throws Exception {
    MvcResult result = put(updateBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(criteriaInDb(teamId)).containsExactlyElementsOf(NEW_CRITERIA);
  }

  @Test
  @DisplayName("更新したとき、definitions_of_doneの同じ行がversion 1になり、ID・タイトル・定義者・定義日時は変わらない（本文にタイトルを含めても更新しない、D4）")
  void shouldUpdateSameRowKeepingDefinition() throws Exception {
    Map<String, Object> before = singleDefinitionRowInDb();
    String bodyWithTitle = updateBody(DEVELOPER_ID).replaceFirst("\\{", "{\"title\":\"別のタイトル\",");

    MvcResult result = put(bodyWithTitle);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    // テストのスキーマは Hibernate が生成し ID の列が BIGINT にならないため、DoD の同一性は応答の ID と、チームの行が 1 つであることで確かめる
    Map<String, Object> row = singleDefinitionRowInDb();
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(row.get("title")).isEqualTo(TITLE);
    assertThat(number(row, "created_by")).isEqualTo(SM_ID.value());
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(before, "created_at"));
    assertThat(dateTime(row, "updated_at")).isAfterOrEqualTo(dateTime(before, "created_at"));
    String response = json(result);
    assertThat(JsonPath.<Object>read(response, "$.id")).isEqualTo(definedId);
    assertThat(JsonPath.<Object>read(response, "$.title")).isEqualTo(TITLE);
    assertThat(JsonPath.<Object>read(response, "$.createdBy"))
        .isEqualTo(String.valueOf(SM_ID.value()));
  }

  @Test
  @DisplayName("応答の定義日時・更新日時は、DBに保存した値と完全に一致する（マイクロ秒への切り捨て、#1287）")
  void shouldReturnTimestampsEqualToStored() throws Exception {
    MvcResult result = put(updateBody(SM_ID));

    Map<String, Object> row = singleDefinitionRowInDb();
    assertThat(LocalDateTime.parse(JsonPath.read(json(result), "$.createdAt")))
        .isEqualTo(dateTime(row, "created_at"));
    assertThat(LocalDateTime.parse(JsonPath.read(json(result), "$.updatedAt")))
        .isEqualTo(dateTime(row, "updated_at"));
  }

  @Test
  @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）ちょうどのとき、200で、DBに切り詰められずに保存される（UC 制約2）")
  void shouldStoreMaxLengthCriterion() throws Exception {
    String content = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH);

    MvcResult result = put(updateBody(SM_ID, List.of(content)));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(criteriaInDb(teamId)).containsExactly(content);
  }

  @Test
  @DisplayName("更新前と同じ項目で更新したとき、200で、versionが1になりイベントが1回発行される（値が同じでも更新として記録する、D8）")
  void shouldUpdateWithSameCriteria() throws Exception {
    MvcResult result = put(updateBody(SM_ID, DEFINED_CRITERIA));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(number(singleDefinitionRowInDb(), "version")).isEqualTo(1);
    assertThat(criteriaInDb(teamId)).containsExactlyElementsOf(DEFINED_CRITERIA);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("更新したとき、DefinitionOfDoneUpdated（EVT-QL-002）が1回発行され、応答のID・チームID・更新後の項目・更新者・保存した更新日時を持つ（後置条件2）")
  void shouldPublishUpdatedOnce() throws Exception {
    MvcResult result = put(updateBody(DEVELOPER_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    DefinitionOfDoneUpdated event = RECORDED_EVENTS.get(0);
    assertThat(String.valueOf(event.definitionOfDoneId().value()))
        .isEqualTo(JsonPath.read(json(result), "$.id"));
    assertThat(event.scrumTeamId()).isEqualTo(teamId);
    assertThat(event.criteria()).containsExactlyElementsOf(NEW_CRITERIA);
    assertThat(event.updatedBy()).isEqualTo(DEVELOPER_ID);
    // 更新日時はマイクロ秒に切り捨ててから保存するため、DB を往復した値と完全に一致する
    assertThat(event.updatedAt()).isEqualTo(dateTime(singleDefinitionRowInDb(), "updated_at"));
  }

  @Test
  @DisplayName("続けて2回更新したとき、行は2回目の項目になり、versionは2、イベントは2回発行される")
  void shouldUpdateTwice() throws Exception {
    put(updateBody(SM_ID));

    MvcResult second = put(updateBody(DEVELOPER_ID, List.of("受け入れテスト合格")));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    assertThat(number(singleDefinitionRowInDb(), "version")).isEqualTo(2);
    assertThat(criteriaInDb(teamId)).containsExactly("受け入れテスト合格");
    assertThat(RECORDED_EVENTS)
        .extracting(DefinitionOfDoneUpdated::criteria)
        .containsExactly(NEW_CRITERIA, List.of("受け入れテスト合格"));
  }

  // ---- 更新履歴の記録（INF-QL-01 履歴管理要、イベント発行ログ） ----

  @Test
  @DisplayName("更新したとき、更新後の項目と更新日時を持つEVT-QL-002がイベント発行ログ（event_publication）に1件保存される（INF-QL-01 履歴管理要）")
  void shouldRecordChangeHistoryInPublicationLog() throws Exception {
    put(updateBody(SM_ID));

    List<String> history = changeHistoryInPublicationLog();
    assertThat(history).hasSize(1);
    assertThat(history.get(0))
        .contains("結合テスト合格")
        .contains("\"updatedAt\"")
        .contains(String.valueOf(teamId.value()));
  }

  @Test
  @DisplayName("2回更新したとき、イベント発行ログにそれぞれの項目を持つEVT-QL-002が2件残る（更新ごとに履歴が残る）")
  void shouldRecordEachUpdateInPublicationLog() throws Exception {
    put(updateBody(SM_ID));
    put(updateBody(DEVELOPER_ID, List.of("受け入れテスト合格")));

    List<String> history = changeHistoryInPublicationLog();
    assertThat(history).hasSize(2);
    assertThat(history.get(0)).contains("結合テスト合格");
    assertThat(history.get(1)).contains("受け入れテスト合格");
  }

  // ---- 入力の必須・文字数（UC 制約1・2、代替フロー4a） ----

  @Test
  @DisplayName("完成基準の項目が空配列のとき、400で、DoDは更新されずイベントも発行されない（代替フロー4a）")
  void shouldRejectEmptyCriteria() throws Exception {
    assertUnchanged(put(updateBody(SM_ID, List.of())), 400, "w.ag.ql.2001");
  }

  @Test
  @DisplayName("空白だけの項目を含むとき、400で、DoDは更新されずイベントも発行されない（UC 制約1）")
  void shouldRejectBlankCriterion() throws Exception {
    assertUnchanged(
        put(updateBody(SM_ID, List.of("結合テスト合格", "   "))), 400, "w.ag.ql.2001");
  }

  @Test
  @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）を1文字超えるとき、400で、DoDは更新されずイベントも発行されない（UC 制約2）")
  void shouldRejectTooLongCriterion() throws Exception {
    String tooLong = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH + 1);

    assertUnchanged(put(updateBody(SM_ID, List.of(tooLong))), 400, "w.ag.ql.2001");
  }

  @Test
  @DisplayName("スクラムチームIDが数値でないとき、400で、DoDは更新されない")
  void shouldRejectNonNumericTeamId() throws Exception {
    assertUnchanged(put("abc", updateBody(SM_ID)), 400, "w.ag.ql.2001");
  }

  // ---- 権限（ACT-03・ACT-04、D11） ----

  @Test
  @DisplayName("チームのPO・チームに関係のない従業員が更新したとき、403で、DoDは更新されずイベントも発行されない")
  void shouldRejectNonScrumMastersAndNonDevelopers() throws Exception {
    for (SnowflakeId actor : List.of(PO_ID, OUTSIDER_ID)) {
      assertUnchanged(put(updateBody(actor)), 403, "w.ag.ql.2002");
    }
  }

  @Test
  @DisplayName("存在しないチームを更新したとき、404ではなく403で、DoDは作られずイベントも発行されない（D11）")
  void shouldRejectNonexistentTeam() throws Exception {
    MvcResult result = put(NONEXISTENT_TEAM_ID, updateBody(SM_ID));

    assertProblem(result, 403, "w.ag.ql.2002");
    assertThat(definitionRowsInDb(NONEXISTENT_TEAM_ID)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("論理削除済みプロダクトのチームを更新したとき、SMでも403で、DoDは作られずイベントも発行されない（D11）")
  void shouldRejectTeamOfDeletedProduct() throws Exception {
    SnowflakeId deletedTeamId = createTeam(PRODUCT_CREATED_AT);

    MvcResult result = put(deletedTeamId, updateBody(SM_ID));

    assertProblem(result, 403, "w.ag.ql.2002");
    assertThat(definitionRowsInDb(deletedTeamId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（DoD が定義済みであること）と判定順（D2・D6） ----

  @Test
  @DisplayName("SMだがチームにDoDが定義されていないとき、404で、DoDは作られずイベントも発行ログも残らない（前置条件2）")
  void shouldRejectUndefinedDefinition() throws Exception {
    SnowflakeId undefinedTeamId = createTeam(null);

    MvcResult result = put(undefinedTeamId, updateBody(SM_ID));

    assertProblem(result, 404, "w.ag.ql.2004");
    assertThat(definitionRowsInDb(undefinedTeamId)).isEmpty();
    assertThat(criteriaInDb(undefinedTeamId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
    assertThat(changeHistoryInPublicationLog()).isEmpty();
  }

  @Test
  @DisplayName("DoDが定義されていないチームに権限のない従業員が更新したとき、404ではなく403を返す（判定順 403 → 404、DoDの有無を明かさない）")
  void shouldReturnForbiddenBeforeNotFound() throws Exception {
    SnowflakeId undefinedTeamId = createTeam(null);

    assertProblem(put(undefinedTeamId, updateBody(OUTSIDER_ID)), 403, "w.ag.ql.2002");
  }

  // ---- 同時の更新（楽観ロック、D5） ----

  @Test
  @DisplayName("読み込んだ後に別の操作でDoDが更新されていたとき（versionの不一致）、409で同時更新のメッセージIDを返し、イベントを発行しない（D5）")
  void shouldReturnConflictOnConcurrentUpdate() throws Exception {
    // 定義した DoD は永続化コンテキストに version 0 のまま残っている。DB の version だけを進めて、別の操作が先に更新した状態にする
    jdbcTemplate.update(
        "UPDATE undecided_ag.definitions_of_done SET version = version + 1 WHERE scrum_team_id = ?",
        teamId.value());

    // 競合した変更は flush できないため、ここでは反映しない。失敗した flush の途中の行はこのトランザクションのロールバックで消えるため、
    // 行の内容は確かめない
    MvcResult result = perform(putRequest(String.valueOf(teamId.value())), updateBody(SM_ID));

    assertProblem(result, 409, "w.ag.ql.2005");
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
