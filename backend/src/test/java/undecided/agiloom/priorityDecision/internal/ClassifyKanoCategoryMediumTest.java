package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.LocalDateTime;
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
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.KanoClassified;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano 分類（UC-PR-005 Kano分類を行う）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam・BacklogItem を用意し、Kano 分類 API（PUT）から、要求項目の照会ポートの実装（requirementBacklog 側の
 * PriorityDecisionBacklogItemQueryImpl）、チーム単位の PO の判定ポートの実装（productDiscovery 側の PriorityDecisionRoleCheckImpl）、
 * kano_classification_results の行の登録・更新、EVT-PR-004（{@link KanoClassified}）の受信までを通して確かめる。テストの準備のため
 * だけに他モジュールのリポジトリとエンティティを使う（EvaluateValueMediumTest と同じ方法。BacklogItem のリポジトリはパッケージ
 * プライベートのため EntityManager で保存する）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ClassifyKanoCategoryMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Kano分類の統合テスト（UC-PR-005）")
class ClassifyKanoCategoryMediumTest {

  static final List<KanoClassified> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    KanoClassifiedRecorder kanoClassifiedRecorder() {
      return new KanoClassifiedRecorder();
    }
  }

  static class KanoClassifiedRecorder {
    @EventListener
    void on(KanoClassified event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_200_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_200_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_200_003L);
  private static final SnowflakeId OTHER_TEAM_PO_ID = SnowflakeId.of(1_200_004L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_200_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  /** 要求項目の既存の価値（requirementBacklog の BacklogItem.value、0〜100）。品質区分はこの値から決まる。 */
  private static final int BACKLOG_ITEM_VALUE = 50;

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 2_000_000L;

  /** PO_ID が PO のチームに属する要求項目。 */
  private SnowflakeId backlogItemId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    SnowflakeId teamId = createTeam(PO_ID, null);
    createTeam(OTHER_TEAM_PO_ID, null);
    backlogItemId = createBacklogItem(teamId);
  }

  /** プロダクトとチーム（PO・SM・開発者がそろう）を作り、チームの ID を返す。deletedAt を指定するとプロダクトを論理削除済みにする。 */
  private SnowflakeId createTeam(SnowflakeId poId, @Nullable LocalDateTime deletedAt) {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PRKano分類統合テスト用プロダクト")
                .description("UC-PR-005")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .deletedAt(deletedAt)
                .build());
    ScrumTeam team =
        scrumTeamRepository.save(
            ScrumTeam.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PRKano分類統合テスト用チーム")
                .businessDomain("テスト領域")
                .poEmployeeId(poId)
                .poName("PO")
                .smEmployeeId(SM_ID)
                .smName("SM")
                .memberEmployeeIds(List.of(poId, SM_ID, DEVELOPER_ID))
                .product(product)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    return team.getId();
  }

  /** チームに属する要求項目（バックログアイテム）を作る。 */
  private SnowflakeId createBacklogItem(SnowflakeId teamId) {
    BacklogItem item =
        BacklogItem.builder()
            .id(SnowflakeId.of(nextId++))
            .title("Kano分類する要求項目")
            .creatorName("PO")
            .creatorEmployeeId(PO_ID)
            .scrumTeamId(teamId)
            .value(BACKLOG_ITEM_VALUE)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build();
    entityManager.persist(item);
    entityManager.flush();
    return item.getId();
  }

  private static String body(SnowflakeId actorId, String kanoCategoryToken) {
    return "{\"actorEmployeeId\":\"%d\",\"kanoCategory\":%s}"
        .formatted(actorId.value(), kanoCategoryToken);
  }

  private static String body(SnowflakeId actorId, KanoCategory category) {
    return body(actorId, "\"" + category.name() + "\"");
  }

  private MvcResult put(String targetBacklogItemId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/backlog-items/" + targetBacklogItemId + "/kano-category")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の変更を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult put(String body) throws Exception {
    return put(String.valueOf(backlogItemId.value()), body);
  }

  private MvcResult putValueScore(int valueScore) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/backlog-items/" + backlogItemId.value() + "/value-score")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"actorEmployeeId\":\"%d\",\"valueScore\":%d}"
                            .formatted(PO_ID.value(), valueScore)))
            .andReturn();
    entityManager.flush();
    return result;
  }

  /**
   * 要求項目の Kano 分類結果の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく要求項目 ID で
   * 行を特定する（EvaluateValueMediumTest と同じ方法）。
   */
  private List<Map<String, Object>> resultRowsInDb(SnowflakeId targetBacklogItemId) {
    return jdbcTemplate.queryForList(
        "SELECT kano_category, evaluated_by, evaluated_at, version, created_at, updated_at"
            + " FROM undecided_ag.kano_classification_results WHERE backlog_item_id = ?",
        targetBacklogItemId.value());
  }

  private Map<String, Object> singleResultRowInDb() {
    List<Map<String, Object>> rows = resultRowsInDb(backlogItemId);
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private List<Map<String, Object>> scoreRowsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT value_score, evaluated_by, evaluated_at, version"
            + " FROM undecided_ag.priority_scores WHERE backlog_item_id = ?",
        backlogItemId.value());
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

  /** 要求項目（BacklogItem）を DB から読み直す。 */
  private BacklogItem backlogItemInDb() {
    entityManager.flush();
    entityManager.clear();
    return Objects.requireNonNull(entityManager.find(BacklogItem.class, backlogItemId));
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> problem = JsonPath.read(json(result), "$");
    assertThat(problem).containsKeys("title", "status", "detail");
    assertThat(problem).doesNotContainKeys("trace", "stackTrace", "exception");
  }

  /** エラー応答で、対象の要求項目の分類結果の行が作られず、イベントも発行されていないことを確かめる。 */
  private void assertNotClassified(MvcResult result, int status) throws Exception {
    assertProblem(result, status);
    assertThat(resultRowsInDb(backlogItemId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー2〜6、後置条件、BUC-PR-02 制約2） ----

  @Test
  @DisplayName("所属チームのPOが分類結果のない要求項目を分類したとき、200を返し、kano_classification_resultsにKanoカテゴリ・評価者・評価日時の行が1つでき、version 0になる")
  void shouldRegisterClassificationResult() throws Exception {
    MvcResult result = put(body(PO_ID, KanoCategory.ATTRACTIVE));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleResultRowInDb();
    assertThat(row.get("kano_category")).isEqualTo("ATTRACTIVE");
    assertThat(number(row, "evaluated_by")).isEqualTo(PO_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(row, "evaluated_at"));
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "evaluated_at"));
    String response = json(result);
    assertThat(JsonPath.<Object>read(response, "$.backlogItemId"))
        .isEqualTo(String.valueOf(backlogItemId.value()));
    assertThat(JsonPath.<Object>read(response, "$.id")).isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(response, "$.kanoCategory")).isEqualTo("ATTRACTIVE");
    assertThat(JsonPath.<Object>read(response, "$.evaluatedBy"))
        .isEqualTo(String.valueOf(PO_ID.value()));
  }

  @Test
  @DisplayName("分類したとき、KanoClassified（EVT-PR-004）が1回発行され、応答の分類結果ID・要求項目ID・Kanoカテゴリ・評価者PO・保存した評価日時を持つ（後置条件）")
  void shouldPublishKanoClassifiedOnce() throws Exception {
    MvcResult result = put(body(PO_ID, KanoCategory.ATTRACTIVE));

    assertThat(RECORDED_EVENTS).hasSize(1);
    KanoClassified event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(json(result), "$.id");
    assertThat(String.valueOf(event.kanoResultId().value())).isEqualTo(responseId);
    assertThat(event.backlogItemId()).isEqualTo(backlogItemId);
    assertThat(event.kanoCategory()).isEqualTo(KanoCategory.ATTRACTIVE);
    assertThat(event.evaluatedBy()).isEqualTo(PO_ID);
    // 評価日時はマイクロ秒に切り捨ててから保存するため、DB を往復した値と完全に一致する（D10）
    assertThat(event.evaluatedAt()).isEqualTo(dateTime(singleResultRowInDb(), "evaluated_at"));
  }

  @Test
  @DisplayName("応答の評価日時は、DBに保存した評価日時と完全に一致する（マイクロ秒への切り捨て、spec 実装方針、D10）")
  void shouldReturnEvaluatedAtEqualToStored() throws Exception {
    MvcResult result = put(body(PO_ID, KanoCategory.ATTRACTIVE));

    LocalDateTime responded = LocalDateTime.parse(JsonPath.read(json(result), "$.evaluatedAt"));
    assertThat(responded).isEqualTo(dateTime(singleResultRowInDb(), "evaluated_at"));
  }

  @Test
  @DisplayName("分類し直したとき、行は1つのまま同じ分類結果ID（応答のID）でKanoカテゴリが新しい値・version 1になり、作成日時は変わらず、イベントは分類ごとに発行される（INF-PR-03 単一性、BR-PR-03、BUC-PR-02 アクティビティ6）")
  void shouldUpdateSameResultOnReclassification() throws Exception {
    MvcResult first = put(body(PO_ID, KanoCategory.ATTRACTIVE));
    Map<String, Object> firstRow = singleResultRowInDb();

    MvcResult second = put(body(PO_ID, KanoCategory.MUST_BE));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleResultRowInDb();
    assertThat(row.get("kano_category")).isEqualTo("MUST_BE");
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(firstRow, "created_at"));
    assertThat(dateTime(row, "evaluated_at"))
        .isAfterOrEqualTo(dateTime(firstRow, "evaluated_at"));
    assertThat(JsonPath.<String>read(json(second), "$.id"))
        .isEqualTo(JsonPath.<String>read(json(first), "$.id"));
    assertThat(RECORDED_EVENTS)
        .extracting(KanoClassified::kanoCategory)
        .containsExactly(KanoCategory.ATTRACTIVE, KanoCategory.MUST_BE);
    assertThat(RECORDED_EVENTS)
        .extracting(KanoClassified::kanoResultId)
        .containsOnly(RECORDED_EVENTS.get(0).kanoResultId());
  }

  @Test
  @DisplayName("同じKanoカテゴリで分類し直したときも、200で行は1つのまま更新され（version 1）、イベントが発行される（D8）")
  void shouldUpdateEvenWhenCategoryUnchanged() throws Exception {
    put(body(PO_ID, KanoCategory.ATTRACTIVE));

    MvcResult second = put(body(PO_ID, KanoCategory.ATTRACTIVE));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleResultRowInDb();
    assertThat(row.get("kano_category")).isEqualTo("ATTRACTIVE");
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  @Test
  @DisplayName("5つのKanoカテゴリのどれでも200で分類でき、DBに同じコード値が入る（UC-PR-005 制約1）")
  void shouldAcceptAllCategories() throws Exception {
    for (KanoCategory category : KanoCategory.values()) {
      MvcResult result = put(body(PO_ID, category));

      assertThat(result.getResponse().getStatus()).as("category %s", category).isEqualTo(200);
      assertThat(singleResultRowInDb().get("kano_category")).isEqualTo(category.name());
    }
  }

  @Test
  @DisplayName("価値の評価をしていない要求項目でも分類でき、priority_scoresに行を作らない（前置条件は要求項目の存在だけ、D11、M3）")
  void shouldClassifyWithoutValueEvaluation() throws Exception {
    MvcResult result = put(body(PO_ID, KanoCategory.ATTRACTIVE));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(scoreRowsInDb()).isEmpty();
  }

  @Test
  @DisplayName("価値を評価済みの要求項目を分類しても、priority_scoresの行（価値スコア・評価者・評価日時・version）は変わらない（M3）")
  void shouldNotChangePriorityScore() throws Exception {
    assertThat(putValueScore(7).getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> before = scoreRowsInDb();
    assertThat(before).hasSize(1);

    MvcResult result = put(body(PO_ID, KanoCategory.ATTRACTIVE));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(scoreRowsInDb()).isEqualTo(before);
  }

  @Test
  @DisplayName("分類しても、要求項目（requirementBacklog の BacklogItem）の価値と品質区分は書き換えない（他モジュールのデータを変更しない）")
  void shouldNotChangeBacklogItem() throws Exception {
    Object qualityCategoryBefore = backlogItemInDb().getQualityCategory();

    put(body(PO_ID, KanoCategory.ATTRACTIVE));

    BacklogItem after = backlogItemInDb();
    assertThat(after.getValue()).isEqualTo(BACKLOG_ITEM_VALUE);
    assertThat((Object) after.getQualityCategory()).isEqualTo(qualityCategoryBefore);
  }

  // ---- 入力エラー（代替フロー3a・制約1） ----

  @Test
  @DisplayName("Kanoカテゴリが未選択（null）・5つのコード値以外のとき、400となり行は作られずイベントも発行されない（代替フロー3a、制約1）")
  void shouldRejectInvalidKanoCategories() throws Exception {
    for (String token : List.of("null", "\"UNKNOWN\"", "\"魅力的品質\"")) {
      assertNotClassified(put(body(PO_ID, token)), 400);
    }
  }

  @Test
  @DisplayName("Kanoカテゴリを本文から省略したとき、400となり行は作られずイベントも発行されない（代替フロー3a）")
  void shouldRejectMissingKanoCategory() throws Exception {
    assertNotClassified(put("{\"actorEmployeeId\":\"%d\"}".formatted(PO_ID.value())), 400);
  }

  @Test
  @DisplayName("分類済みの要求項目に未知のKanoカテゴリを送ったとき、400となり行は元のカテゴリ・versionのままでイベントも増えない")
  void shouldKeepResultOnInvalidReclassification() throws Exception {
    put(body(PO_ID, KanoCategory.ATTRACTIVE));

    MvcResult result = put(body(PO_ID, "\"UNKNOWN\""));

    assertProblem(result, 400);
    Map<String, Object> row = singleResultRowInDb();
    assertThat(row.get("kano_category")).isEqualTo("ATTRACTIVE");
    assertThat(number(row, "version")).isZero();
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("要求項目IDが数値でないとき、400となりイベントも発行されない")
  void shouldRejectNonNumericBacklogItemId() throws Exception {
    assertNotClassified(put("abc", body(PO_ID, KanoCategory.ATTRACTIVE)), 400);
  }

  // ---- 権限（所属チームの PO のみ、ACT-02、EVT-PR-004 権限要件） ----

  @Test
  @DisplayName("開発者・SM・チーム外の従業員・別チームのPOが分類したとき、403となり行は作られずイベントも発行されない")
  void shouldRejectNonProductOwners() throws Exception {
    for (SnowflakeId actor : List.of(DEVELOPER_ID, SM_ID, OUTSIDER_ID, OTHER_TEAM_PO_ID)) {
      assertNotClassified(put(body(actor, KanoCategory.ATTRACTIVE)), 403);
    }
  }

  @Test
  @DisplayName("論理削除済みのプロダクトのチームに属する要求項目は、そのチームのPOでも403となり行は作られない")
  void shouldRejectWhenProductDeleted() throws Exception {
    SnowflakeId deletedProductTeamId = createTeam(PO_ID, CREATED_AT.plusDays(1));
    SnowflakeId itemOfDeletedProduct = createBacklogItem(deletedProductTeamId);

    MvcResult result =
        put(String.valueOf(itemOfDeletedProduct.value()), body(PO_ID, KanoCategory.ATTRACTIVE));

    assertProblem(result, 403);
    assertThat(resultRowsInDb(itemOfDeletedProduct)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（分類対象の要求項目が存在すること） ----

  @Test
  @DisplayName("存在しない要求項目を分類したとき、404となりdetailに要求項目IDを含み、行は作られずイベントも発行されない（前置条件）")
  void shouldRejectMissingBacklogItem() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = put(String.valueOf(missingId.value()), body(PO_ID, KanoCategory.ATTRACTIVE));

    assertProblem(result, 404);
    assertThat(JsonPath.<String>read(json(result), "$.detail"))
        .contains(String.valueOf(missingId.value()));
    assertThat(resultRowsInDb(missingId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
