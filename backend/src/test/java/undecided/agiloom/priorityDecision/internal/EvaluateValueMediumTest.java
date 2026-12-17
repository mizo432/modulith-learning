package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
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
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.ValueEvaluated;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 価値の評価（UC-PR-004 価値を評価する）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam・BacklogItem を用意し、価値評価 API（PUT）から、要求項目の照会ポートの実装（requirementBacklog 側の
 * PriorityDecisionBacklogItemQueryImpl）、チーム単位の PO の判定ポートの実装（productDiscovery 側の PriorityDecisionRoleCheckImpl）、
 * priority_scores の行の登録・更新、EVT-PR-003（{@link ValueEvaluated}）の受信までを通して確かめる。テストの準備のためだけに他モジュールの
 * リポジトリとエンティティを使う（UpdateEvaluationCriteriaMediumTest と同じ方法。BacklogItem のリポジトリはパッケージプライベートのため
 * EntityManager で保存する）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, EvaluateValueMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("価値の評価の統合テスト（UC-PR-004）")
class EvaluateValueMediumTest {

  static final List<ValueEvaluated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ValueEvaluatedRecorder valueEvaluatedRecorder() {
      return new ValueEvaluatedRecorder();
    }
  }

  static class ValueEvaluatedRecorder {
    @EventListener
    void on(ValueEvaluated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_190_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_190_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_190_003L);
  private static final SnowflakeId OTHER_TEAM_PO_ID = SnowflakeId.of(1_190_004L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_190_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  /** 要求項目の既存の価値（requirementBacklog の BacklogItem.value、0〜100）。価値の評価で書き換えないことを確かめる。 */
  private static final int BACKLOG_ITEM_VALUE = 50;

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_900_000L;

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
                .name("PR価値評価統合テスト用プロダクト")
                .description("UC-PR-004")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .deletedAt(deletedAt)
                .build());
    ScrumTeam team =
        scrumTeamRepository.save(
            ScrumTeam.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PR価値評価統合テスト用チーム")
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
            .title("価値を評価する要求項目")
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

  private static String body(SnowflakeId actorId, String valueScoreToken) {
    return "{\"actorEmployeeId\":\"%d\",\"valueScore\":%s}".formatted(actorId.value(), valueScoreToken);
  }

  private static String body(SnowflakeId actorId, int valueScore) {
    return body(actorId, String.valueOf(valueScore));
  }

  private MvcResult put(String targetBacklogItemId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/backlog-items/" + targetBacklogItemId + "/value-score")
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

  /**
   * 要求項目の優先順位スコアの行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく要求項目 ID で
   * 行を特定する（UpdateEvaluationCriteriaMediumTest と同じ方法）。
   */
  private List<Map<String, Object>> scoreRowsInDb(SnowflakeId targetBacklogItemId) {
    return jdbcTemplate.queryForList(
        "SELECT value_score, status, evaluated_by, evaluated_at, version, created_at, updated_at"
            + " FROM undecided_ag.priority_scores WHERE backlog_item_id = ?",
        targetBacklogItemId.value());
  }

  private Map<String, Object> singleScoreRowInDb() {
    List<Map<String, Object>> rows = scoreRowsInDb(backlogItemId);
    assertThat(rows).hasSize(1);
    return rows.get(0);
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

  /** 要求項目の価値（BacklogItem.value）を DB から読み直す。 */
  private @Nullable Integer backlogItemValueInDb() {
    entityManager.flush();
    entityManager.clear();
    return Objects.requireNonNull(entityManager.find(BacklogItem.class, backlogItemId)).getValue();
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> problem = JsonPath.read(json(result), "$");
    assertThat(problem).containsKeys("title", "status", "detail");
    assertThat(problem).doesNotContainKeys("trace", "stackTrace", "exception");
  }

  /** エラー応答で、対象の要求項目のスコアの行が作られず、イベントも発行されていないことを確かめる。 */
  private void assertNotEvaluated(MvcResult result, int status) throws Exception {
    assertProblem(result, status);
    assertThat(scoreRowsInDb(backlogItemId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー3〜5、後置条件、BUC-PR-02 制約2） ----

  @Test
  @DisplayName("所属チームのPOがスコアのない要求項目を評価したとき、200を返し、priority_scoresに価値スコア・評価中・評価者・評価日時の行が1つでき、version 0になる")
  void shouldRegisterScore() throws Exception {
    MvcResult result = put(body(PO_ID, 7));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleScoreRowInDb();
    assertThat(number(row, "value_score")).isEqualTo(7);
    assertThat(row.get("status")).isEqualTo("EVALUATING");
    assertThat(number(row, "evaluated_by")).isEqualTo(PO_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "evaluated_at"));
    String response = json(result);
    assertThat(JsonPath.<Object>read(response, "$.backlogItemId"))
        .isEqualTo(String.valueOf(backlogItemId.value()));
    assertThat(JsonPath.<Object>read(response, "$.id")).isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(response, "$.valueScore")).isEqualTo(7);
    assertThat(JsonPath.<Object>read(response, "$.status")).isEqualTo("EVALUATING");
    assertThat(JsonPath.<Object>read(response, "$.evaluatedBy"))
        .isEqualTo(String.valueOf(PO_ID.value()));
  }

  @Test
  @DisplayName("評価したとき、ValueEvaluated（EVT-PR-003）が1回発行され、応答のスコアID・要求項目ID・価値スコア・評価者PO・保存した評価日時を持つ（後置条件）")
  void shouldPublishValueEvaluatedOnce() throws Exception {
    MvcResult result = put(body(PO_ID, 7));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ValueEvaluated event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(json(result), "$.id");
    assertThat(String.valueOf(event.scoreId().value())).isEqualTo(responseId);
    assertThat(event.backlogItemId()).isEqualTo(backlogItemId);
    assertThat(event.valueScore()).isEqualTo(7);
    assertThat(event.evaluatedBy()).isEqualTo(PO_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した評価日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.evaluatedAt())
        .isCloseTo(dateTime(singleScoreRowInDb(), "evaluated_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("評価し直したとき、行は1つのまま同じスコアID（応答のID）で価値スコアが新しい値・version 1になり、イベントは評価ごとに発行される（INF-PR-02 単一性、BUC-PR-02 アクティビティ6）")
  void shouldUpdateSameScoreOnReevaluation() throws Exception {
    MvcResult first = put(body(PO_ID, 7));
    LocalDateTime firstEvaluatedAt = dateTime(singleScoreRowInDb(), "evaluated_at");

    MvcResult second = put(body(PO_ID, 3));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleScoreRowInDb();
    assertThat(number(row, "value_score")).isEqualTo(3);
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "evaluated_at")).isAfterOrEqualTo(firstEvaluatedAt);
    assertThat(JsonPath.<String>read(json(second), "$.id"))
        .isEqualTo(JsonPath.<String>read(json(first), "$.id"));
    assertThat(RECORDED_EVENTS).extracting(ValueEvaluated::valueScore).containsExactly(7, 3);
    assertThat(RECORDED_EVENTS)
        .extracting(ValueEvaluated::scoreId)
        .containsOnly(RECORDED_EVENTS.get(0).scoreId());
  }

  @Test
  @DisplayName("価値スコアが下限・上限ちょうどのとき、200で評価できる（境界値、UC-PR-004 制約1）")
  void shouldAcceptBoundaries() throws Exception {
    MvcResult min = put(body(PO_ID, PriorityScore.VALUE_SCORE_MIN));
    assertThat(min.getResponse().getStatus()).isEqualTo(200);
    assertThat(number(singleScoreRowInDb(), "value_score")).isEqualTo(PriorityScore.VALUE_SCORE_MIN);

    MvcResult max = put(body(PO_ID, PriorityScore.VALUE_SCORE_MAX));
    assertThat(max.getResponse().getStatus()).isEqualTo(200);
    assertThat(number(singleScoreRowInDb(), "value_score")).isEqualTo(PriorityScore.VALUE_SCORE_MAX);
  }

  @Test
  @DisplayName("評価しても、要求項目（requirementBacklog の BacklogItem）の価値は書き換えない（他モジュールのデータを変更しない）")
  void shouldNotChangeBacklogItemValue() throws Exception {
    put(body(PO_ID, 7));

    assertThat(backlogItemValueInDb()).isEqualTo(BACKLOG_ITEM_VALUE);
  }

  // ---- 入力エラー（代替フロー3a・制約1） ----

  @Test
  @DisplayName("価値スコアが下限より1小さい・上限より1大きい・小数・nullのとき、400となり行は作られずイベントも発行されない")
  void shouldRejectInvalidValueScores() throws Exception {
    for (String token :
        List.of(
            String.valueOf(PriorityScore.VALUE_SCORE_MIN - 1),
            String.valueOf(PriorityScore.VALUE_SCORE_MAX + 1),
            "5.5",
            "null")) {
      assertNotEvaluated(put(body(PO_ID, token)), 400);
    }
  }

  @Test
  @DisplayName("評価済みの要求項目に範囲外の価値スコアを送ったとき、400となり行は元の値・versionのままでイベントも増えない")
  void shouldKeepScoreOnInvalidReevaluation() throws Exception {
    put(body(PO_ID, 7));

    MvcResult result = put(body(PO_ID, PriorityScore.VALUE_SCORE_MAX + 1));

    assertProblem(result, 400);
    Map<String, Object> row = singleScoreRowInDb();
    assertThat(number(row, "value_score")).isEqualTo(7);
    assertThat(number(row, "version")).isZero();
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("要求項目IDが数値でないとき、400となりイベントも発行されない")
  void shouldRejectNonNumericBacklogItemId() throws Exception {
    assertNotEvaluated(put("abc", body(PO_ID, 7)), 400);
  }

  // ---- 権限（所属チームの PO のみ、ACT-02、EVT-PR-003 権限要件） ----

  @Test
  @DisplayName("開発者・SM・チーム外の従業員・別チームのPOが評価したとき、403となり行は作られずイベントも発行されない")
  void shouldRejectNonProductOwners() throws Exception {
    for (SnowflakeId actor : List.of(DEVELOPER_ID, SM_ID, OUTSIDER_ID, OTHER_TEAM_PO_ID)) {
      assertNotEvaluated(put(body(actor, 7)), 403);
    }
  }

  @Test
  @DisplayName("論理削除済みのプロダクトのチームに属する要求項目は、そのチームのPOでも403となり行は作られない")
  void shouldRejectWhenProductDeleted() throws Exception {
    SnowflakeId deletedProductTeamId = createTeam(PO_ID, CREATED_AT.plusDays(1));
    SnowflakeId itemOfDeletedProduct = createBacklogItem(deletedProductTeamId);

    MvcResult result = put(String.valueOf(itemOfDeletedProduct.value()), body(PO_ID, 7));

    assertProblem(result, 403);
    assertThat(scoreRowsInDb(itemOfDeletedProduct)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（評価対象の要求項目が存在すること） ----

  @Test
  @DisplayName("存在しない要求項目を評価したとき、404となりdetailに要求項目IDを含み、行は作られずイベントも発行されない（前置条件）")
  void shouldRejectMissingBacklogItem() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = put(String.valueOf(missingId.value()), body(PO_ID, 7));

    assertProblem(result, 404);
    assertThat(JsonPath.<String>read(json(result), "$.detail"))
        .contains(String.valueOf(missingId.value()));
    assertThat(scoreRowsInDb(missingId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
