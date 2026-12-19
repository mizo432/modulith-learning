package undecided.agiloom.qualityVerification.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneDefined;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done の定義（UC-QL-001 Definition of Doneを定義する）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam を用意し、定義 API（POST）から、チーム単位の SM・開発者の判定ポートの実装（productDiscovery 側の
 * QualityVerificationRoleCheckImpl）、definitions_of_done と definition_of_done_criteria の行の登録、EVT-QL-001
 * （{@link DefinitionOfDoneDefined}）の受信までを通して確かめる。SM と開発者だけに許し、PO・無関係な人・存在しないチーム・論理削除済み
 * プロダクトのチームは 403 にする（docs/plans/issue-1033-plan.md M4・D7）。テストの準備のためだけに他モジュールのリポジトリと
 * エンティティを使う（EstimateCostMediumTest と同じ方法）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  DefineDefinitionOfDoneMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("Definition of Done定義の統合テスト（UC-QL-001）")
class DefineDefinitionOfDoneMediumTest {

  static final List<DefinitionOfDoneDefined> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    DefinitionOfDoneDefinedRecorder definitionOfDoneDefinedRecorder() {
      return new DefinitionOfDoneDefinedRecorder();
    }
  }

  static class DefinitionOfDoneDefinedRecorder {
    @EventListener
    void on(DefinitionOfDoneDefined event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_500_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_500_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_500_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_500_999L);
  private static final SnowflakeId NONEXISTENT_TEAM_ID = SnowflakeId.of(9_999_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final String TITLE = "チームの完成の定義";
  private static final List<String> CRITERIA =
      List.of("コードレビュー済み", "単体テスト合格", "ドキュメント更新済み");

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 5_000_000L;

  /** PO_ID が PO、SM_ID が SM、DEVELOPER_ID が開発者のチーム。 */
  private SnowflakeId teamId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    teamId = createTeam(null);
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
                .name("QL DoD定義統合テスト用プロダクト")
                .description("UC-QL-001")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .deletedAt(deletedAt)
                .build());
    ScrumTeam team =
        scrumTeamRepository.save(
            ScrumTeam.builder()
                .id(SnowflakeId.of(nextId++))
                .name("QL DoD定義統合テスト用チーム")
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
    return team.getId();
  }

  private static String quoted(String value) {
    return "\"" + value + "\"";
  }

  private static String body(SnowflakeId actorId, String title, List<String> criteria) {
    return "{\"actorEmployeeId\":\"%d\",\"title\":%s,\"criteria\":%s}"
        .formatted(
            actorId.value(),
            quoted(title),
            criteria.stream()
                .map(DefineDefinitionOfDoneMediumTest::quoted)
                .collect(Collectors.joining(",", "[", "]")));
  }

  private static String body(SnowflakeId actorId) {
    return body(actorId, TITLE, CRITERIA);
  }

  private MvcResult post(SnowflakeId targetTeamId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/scrum-teams/" + targetTeamId.value() + "/definition-of-done")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の変更を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(String body) throws Exception {
    return post(teamId, body);
  }

  /**
   * チームの DoD の行を返す。テストのスキーマは Hibernate が生成するため、ID ではなくスクラムチーム ID で行を特定する
   * （EstimateCostMediumTest と同じ方法）。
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

  /** チームの DoD の完成基準の項目を、表示順に返す。 */
  private List<String> criteriaInDb(SnowflakeId targetTeamId) {
    return jdbcTemplate.queryForList(
        "SELECT c.content FROM undecided_ag.definition_of_done_criteria c"
            + " JOIN undecided_ag.definitions_of_done d ON c.definition_of_done_id = d.id"
            + " WHERE d.scrum_team_id = ? ORDER BY c.display_order",
        String.class,
        targetTeamId.value());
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

  /** エラー応答で、対象チームの DoD の行が作られず、イベントも発行されていないことを確かめる。 */
  private void assertNotDefined(MvcResult result, int status, String messageId) throws Exception {
    assertProblem(result, status, messageId);
    assertThat(definitionRowsInDb(teamId)).isEmpty();
    assertThat(criteriaInDb(teamId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー3〜5、後置条件） ----

  @Test
  @DisplayName("チームのSMが定義したとき、201を返し、definitions_of_doneに1行（タイトル・定義者・version 0）、definition_of_done_criteriaに項目が入力の順で保存される")
  void shouldRegisterDefinitionByScrumMaster() throws Exception {
    MvcResult result = post(body(SM_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = singleDefinitionRowInDb();
    assertThat(row.get("title")).isEqualTo(TITLE);
    assertThat(number(row, "created_by")).isEqualTo(SM_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
    assertThat(criteriaInDb(teamId)).containsExactlyElementsOf(CRITERIA);
    String response = json(result);
    assertThat(JsonPath.<Object>read(response, "$.id")).isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(response, "$.scrumTeamId"))
        .isEqualTo(String.valueOf(teamId.value()));
    assertThat(JsonPath.<Object>read(response, "$.createdBy"))
        .isEqualTo(String.valueOf(SM_ID.value()));
    assertThat(JsonPath.<List<String>>read(response, "$.criteria"))
        .containsExactlyElementsOf(CRITERIA);
  }

  @Test
  @DisplayName("チームの開発者が定義したとき、201を返し、行が1つできる（ACT-04）")
  void shouldRegisterDefinitionByDeveloper() throws Exception {
    MvcResult result = post(body(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(number(singleDefinitionRowInDb(), "created_by")).isEqualTo(DEVELOPER_ID.value());
  }

  @Test
  @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）ちょうどのとき、201で、DBに切り詰められずに保存される（UC 制約2）")
  void shouldStoreMaxLengthCriterion() throws Exception {
    String content = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH);

    MvcResult result = post(body(SM_ID, TITLE, List.of(content)));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(criteriaInDb(teamId)).containsExactly(content);
  }

  @Test
  @DisplayName("定義したとき、DefinitionOfDoneDefined（EVT-QL-001）が1回発行され、応答のID・チームID・項目・定義者・保存した定義日時を持つ（後置条件2）")
  void shouldPublishDefinedOnce() throws Exception {
    MvcResult result = post(body(SM_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    DefinitionOfDoneDefined event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(json(result), "$.id");
    assertThat(String.valueOf(event.definitionOfDoneId().value())).isEqualTo(responseId);
    assertThat(event.scrumTeamId()).isEqualTo(teamId);
    assertThat(event.criteria()).containsExactlyElementsOf(CRITERIA);
    assertThat(event.definedBy()).isEqualTo(SM_ID);
    // 定義日時はマイクロ秒に切り捨ててから保存するため、DB を往復した値と完全に一致する
    assertThat(event.definedAt()).isEqualTo(dateTime(singleDefinitionRowInDb(), "created_at"));
  }

  @Test
  @DisplayName("応答の作成日時・更新日時は、DBに保存した値と完全に一致する（マイクロ秒への切り捨て、#1287）")
  void shouldReturnCreatedAtEqualToStored() throws Exception {
    MvcResult result = post(body(DEVELOPER_ID));

    Map<String, Object> row = singleDefinitionRowInDb();
    assertThat(LocalDateTime.parse(JsonPath.read(json(result), "$.createdAt")))
        .isEqualTo(dateTime(row, "created_at"));
    assertThat(LocalDateTime.parse(JsonPath.read(json(result), "$.updatedAt")))
        .isEqualTo(dateTime(row, "updated_at"));
  }

  // ---- 権限（ACT-03・ACT-04、M4・D7） ----

  @Test
  @DisplayName("チームのPOが定義したとき、メンバーに含まれていても403で、行もイベントも作らない（M4）")
  void shouldRejectProductOwner() throws Exception {
    assertNotDefined(post(body(PO_ID)), 403, "w.ag.ql.2002");
  }

  @Test
  @DisplayName("チームに関係のない従業員が定義したとき、403で、行もイベントも作らない")
  void shouldRejectOutsider() throws Exception {
    assertNotDefined(post(body(OUTSIDER_ID)), 403, "w.ag.ql.2002");
  }

  @Test
  @DisplayName("存在しないチームに定義したとき、404ではなく403で、行もイベントも作らない（D7）")
  void shouldRejectNonexistentTeam() throws Exception {
    MvcResult result = post(NONEXISTENT_TEAM_ID, body(SM_ID));

    assertProblem(result, 403, "w.ag.ql.2002");
    assertThat(definitionRowsInDb(NONEXISTENT_TEAM_ID)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("論理削除済みプロダクトのチームに定義したとき、SMでも403で、行もイベントも作らない（D7）")
  void shouldRejectTeamOfDeletedProduct() throws Exception {
    SnowflakeId deletedTeamId = createTeam(CREATED_AT);

    MvcResult result = post(deletedTeamId, body(SM_ID));

    assertProblem(result, 403, "w.ag.ql.2002");
    assertThat(definitionRowsInDb(deletedTeamId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- チームごとに 1 つ（D1）と判定順（D5） ----

  @Test
  @DisplayName("定義済みのチームに再び定義したとき、409で、行は1つのまま最初の内容が残り、イベントは最初の1回だけ（D1）")
  void shouldRejectSecondDefinition() throws Exception {
    post(body(SM_ID));

    MvcResult second = post(body(DEVELOPER_ID, "別のタイトル", List.of("別の基準")));

    assertProblem(second, 409, "w.ag.ql.2003");
    Map<String, Object> row = singleDefinitionRowInDb();
    assertThat(row.get("title")).isEqualTo(TITLE);
    assertThat(number(row, "created_by")).isEqualTo(SM_ID.value());
    assertThat(criteriaInDb(teamId)).containsExactlyElementsOf(CRITERIA);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("定義済みのチームに権限のない従業員が定義したとき、409ではなく403を返す（判定順 403 → 409、D5）")
  void shouldReturnForbiddenBeforeConflict() throws Exception {
    post(body(SM_ID));

    assertProblem(post(body(OUTSIDER_ID)), 403, "w.ag.ql.2002");
  }

  // ---- 入力の必須・文字数（UC 制約1・2、代替フロー3a） ----

  @Test
  @DisplayName("完成基準の項目が空配列のとき、400で、行もイベントも作らない（代替フロー3a）")
  void shouldRejectEmptyCriteria() throws Exception {
    assertNotDefined(post(body(SM_ID, TITLE, List.of())), 400, "w.ag.ql.2001");
  }

  @Test
  @DisplayName("空白だけの項目を含むとき、400で、行もイベントも作らない（UC 制約1）")
  void shouldRejectBlankCriterion() throws Exception {
    assertNotDefined(
        post(body(SM_ID, TITLE, List.of("コードレビュー済み", "   "))), 400, "w.ag.ql.2001");
  }

  @Test
  @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）を1文字超えるとき、400で、行もイベントも作らない（UC 制約2）")
  void shouldRejectTooLongCriterion() throws Exception {
    String tooLong = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH + 1);

    assertNotDefined(post(body(SM_ID, TITLE, List.of(tooLong))), 400, "w.ag.ql.2001");
  }

  @Test
  @DisplayName("タイトルが空白だけのとき、400で、行もイベントも作らない（M7）")
  void shouldRejectBlankTitle() throws Exception {
    assertNotDefined(post(body(SM_ID, "  ", CRITERIA)), 400, "w.ag.ql.2001");
  }

  // 表示順が 10 以上になっても、文字列ではなく数値の順で並ぶことを確かめるため 10 件を超える項目を使う
  @Test
  @DisplayName("項目を多数（20件）入力したとき、201で、すべての項目が入力の順に保存される（項目数の上限なし、D3）")
  void shouldStoreManyCriteriaInOrder() throws Exception {
    List<String> many = Stream.iterate(1, i -> i + 1).limit(20).map(i -> "基準" + i).toList();

    MvcResult result = post(body(SM_ID, TITLE, many));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(criteriaInDb(teamId)).containsExactlyElementsOf(many);
  }
}
