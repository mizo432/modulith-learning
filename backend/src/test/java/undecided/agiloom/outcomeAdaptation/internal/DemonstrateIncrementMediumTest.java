package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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
import undecided.agiloom.outcomeAdaptation.spi.DemoOutcome;
import undecided.agiloom.outcomeAdaptation.spi.IncrementDemonstrated;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * インクリメントのデモ（UC-SR-006）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint・Sprint Backlog 項目を保存して Sprint Review を開始・準備し、デモ記録 API から
 * 権限・Sprint Backlog のポートの実装、デモ対象テーブル（sprint_review_demo_targets）への保存、参照 API、
 * EVT-SR-006 の受信までを通して確かめる。開催中（IN_PROGRESS）への遷移は UC-SR-006 の範囲外のため、DB の状態を直接更新する。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  DemonstrateIncrementMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("インクリメントのデモの統合テスト（UC-SR-006）")
class DemonstrateIncrementMediumTest {

  static final List<IncrementDemonstrated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    IncrementDemonstratedRecorder incrementDemonstratedRecorder() {
      return new IncrementDemonstratedRecorder();
    }
  }

  static class IncrementDemonstratedRecorder {
    @EventListener
    void on(IncrementDemonstrated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(980_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(980_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(980_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String SEARCH = "検索機能";
  private static final String EXPORT = "CSV出力";
  private static final String SEARCH_WORK = "全文検索の実装";
  private static final String EXPORT_WORK = "CSV出力の実装";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private PrepareSprintReviewCommandService prepareSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 990_000L;

  private SnowflakeId sprintId;
  private SnowflakeId searchItemId;
  private SnowflakeId exportItemId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
    searchItemId = createDoneBacklogItem(SEARCH_WORK);
    exportItemId = createDoneBacklogItem(EXPORT_WORK);
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SRデモ統合テスト用プロダクト")
                .description("UC-SR-006")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SRデモ統合テスト用チーム")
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
    return teamId;
  }

  private SnowflakeId createCompletedSprint() {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(nextId++))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.COMPLETED)
            .teamId(createTeam())
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return id;
  }

  private SnowflakeId createDoneBacklogItem(String workDescription) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            sprintId,
            SnowflakeId.of(nextId++),
            workDescription,
            TaskStatus.DONE,
            null,
            CREATED_AT,
            CREATED_AT,
            null));
    return id;
  }

  /** Sprint Review を開始し、2件のデモ対象を準備する。状態は準備完了（PREPARED）。 */
  private void startAndPrepareReview() {
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
    prepareSprintReviewCommandService.execute(
        new PrepareSprintReviewCommand(
            sprintId,
            DEVELOPER_ID,
            null,
            List.of(
                new PrepareSprintReviewCommand.DemoTarget(SEARCH, "全文検索のデモ", searchItemId),
                new PrepareSprintReviewCommand.DemoTarget(EXPORT, "CSV出力のデモ", exportItemId)),
            List.of(),
            false));
    flushAndClear();
  }

  /** 準備した Sprint Review を開催中（IN_PROGRESS）にする。 */
  private void startAndPrepareReviewInProgress() {
    startAndPrepareReview();
    jdbcTemplate.update(
        "UPDATE undecided_ag.sprint_reviews SET status = 'IN_PROGRESS' WHERE sprint_id = ?",
        sprintId.value());
    entityManager.clear();
  }

  /** JdbcTemplate は Hibernate の未反映の更新を見ないため反映し、1次キャッシュも捨てて別リクエストを再現する。 */
  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private MvcResult getReview() throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId.value() + "/sprint-review"))
        .andReturn();
  }

  /**
   * 参照 API の応答から、インクリメント名に対応するデモ対象の ID を返す。テストのスキーマは Hibernate が生成し、{@code @Id}
   * の SnowflakeId 列は JdbcTemplate で数値として読めないため、参照 API の応答（ID は文字列）で読む。
   */
  private String demoTargetIdOf(String incrementName) throws Exception {
    List<String> ids =
        JsonPath.read(
            getReview().getResponse().getContentAsString(),
            "$.demoTargets[?(@.incrementName == '" + incrementName + "')].id");
    assertThat(ids).hasSize(1);
    return ids.get(0);
  }

  private MvcResult postDemonstration(String demoTargetId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/"
                        + sprintId.value()
                        + "/sprint-review/demo-targets/"
                        + demoTargetId
                        + "/demonstration")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static String succeededBody(SnowflakeId actorId) {
    return """
        {"actorEmployeeId":"%s",
         "description":"キーワード検索を実演",
         "outcome":"SUCCEEDED",
         "result":"検索結果が1秒以内に表示された"}
        """
        .formatted(actorId.value());
  }

  private static String failedBody() {
    return """
        {"actorEmployeeId":"%s",
         "outcome":"FAILED",
         "result":"文字化けした",
         "failureReason":"文字コードの指定漏れ"}
        """
        .formatted(DEVELOPER_ID.value());
  }

  private Map<String, Object> demoRow(String incrementName) {
    return jdbcTemplate.queryForMap(
        "SELECT c.description, c.demo_outcome, c.demo_result, c.failure_reason, c.demonstrated_at"
            + " FROM undecided_ag.sprint_review_demo_targets c"
            + " JOIN undecided_ag.sprint_reviews r ON c.sprint_review_id = r.id"
            + " WHERE r.sprint_id = ? AND c.increment_name = ?",
        sprintId.value(),
        incrementName);
  }

  private void assertNotDemonstratedInDb(String incrementName, String preparedDescription) {
    Map<String, Object> row = demoRow(incrementName);
    assertThat(row.get("description")).isEqualTo(preparedDescription);
    assertThat(row.get("demo_outcome")).isNull();
    assertThat(row.get("demo_result")).isNull();
    assertThat(row.get("failure_reason")).isNull();
    assertThat(row.get("demonstrated_at")).isNull();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("準備しただけのデモ対象は、参照APIで成否・実施結果・失敗の理由・実施日時がnullで返る（未デモ）")
  void preparedTargetsShouldNotBeDemonstrated() throws Exception {
    startAndPrepareReviewInProgress();

    String json = getReview().getResponse().getContentAsString();

    assertThat(JsonPath.<List<Object>>read(json, "$.demoTargets[*].outcome"))
        .hasSize(2)
        .containsOnlyNulls();
    assertThat(JsonPath.<List<Object>>read(json, "$.demoTargets[*].result")).containsOnlyNulls();
    assertThat(JsonPath.<List<Object>>read(json, "$.demoTargets[*].failureReason"))
        .containsOnlyNulls();
    assertThat(JsonPath.<List<Object>>read(json, "$.demoTargets[*].demonstratedAt"))
        .containsOnlyNulls();
  }

  @Test
  @DisplayName("開発者が開催中のReviewで成功のデモを記録したとき、200となり、選んだデモ対象の行に説明・成否・実施結果・実施日時が保存される（基本フロー2〜7、後置条件1）")
  void shouldPersistSucceededDemo() throws Exception {
    startAndPrepareReviewInProgress();
    String searchId = demoTargetIdOf(SEARCH);

    MvcResult result = postDemonstration(searchId, succeededBody(DEVELOPER_ID));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = demoRow(SEARCH);
    assertThat(row.get("description")).isEqualTo("キーワード検索を実演");
    assertThat(row.get("demo_outcome")).isEqualTo("SUCCEEDED");
    assertThat(row.get("demo_result")).isEqualTo("検索結果が1秒以内に表示された");
    assertThat(row.get("failure_reason")).isNull();
    assertThat(row.get("demonstrated_at")).isNotNull();
    // 選ばなかったデモ対象の行は変わらない
    assertNotDemonstratedInDb(EXPORT, "CSV出力のデモ");
    // 応答のデモ対象にも記録が出る
    String json = result.getResponse().getContentAsString();
    assertThat(
            JsonPath.<List<String>>read(
                json, "$.demoTargets[?(@.id == '" + searchId + "')].outcome"))
        .containsExactly("SUCCEEDED");
  }

  @Test
  @DisplayName("失敗のデモを記録したとき、失敗と失敗の理由がDBに保存され、参照APIでも読み直せる（代替フロー4a）")
  void shouldPersistFailedDemo() throws Exception {
    startAndPrepareReviewInProgress();
    String exportId = demoTargetIdOf(EXPORT);

    MvcResult result = postDemonstration(exportId, failedBody());
    flushAndClear();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = demoRow(EXPORT);
    assertThat(row.get("demo_outcome")).isEqualTo("FAILED");
    assertThat(row.get("demo_result")).isEqualTo("文字化けした");
    assertThat(row.get("failure_reason")).isEqualTo("文字コードの指定漏れ");
    // 説明を省略したので準備時の説明が残る
    assertThat(row.get("description")).isEqualTo("CSV出力のデモ");
    String json = getReview().getResponse().getContentAsString();
    String path = "$.demoTargets[?(@.id == '" + exportId + "')]";
    assertThat(JsonPath.<List<String>>read(json, path + ".outcome")).containsExactly("FAILED");
    assertThat(JsonPath.<List<String>>read(json, path + ".failureReason"))
        .containsExactly("文字コードの指定漏れ");
    assertThat(JsonPath.<List<String>>read(json, path + ".demonstratedAt")).doesNotContainNull();
  }

  @Test
  @DisplayName("2件のデモ対象を順に記録したとき、両方の行に記録が残り、EVT-SR-006がデモ対象ごとに1件ずつ発行される（代替フロー2a、後置条件2）")
  void shouldRecordEachTargetAndPublishEvents() throws Exception {
    startAndPrepareReviewInProgress();
    String searchId = demoTargetIdOf(SEARCH);
    String exportId = demoTargetIdOf(EXPORT);

    MvcResult first = postDemonstration(searchId, succeededBody(DEVELOPER_ID));
    flushAndClear();
    MvcResult second = postDemonstration(exportId, failedBody());
    entityManager.flush();

    assertThat(first.getResponse().getStatus()).isEqualTo(200);
    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    assertThat(demoRow(SEARCH).get("demo_outcome")).isEqualTo("SUCCEEDED");
    assertThat(demoRow(EXPORT).get("demo_outcome")).isEqualTo("FAILED");
    assertThat(RECORDED_EVENTS)
        .extracting(
            event -> String.valueOf(event.demoTargetId().value()),
            IncrementDemonstrated::incrementName,
            IncrementDemonstrated::outcome)
        .containsExactly(
            tuple(searchId, SEARCH, DemoOutcome.SUCCEEDED),
            tuple(exportId, EXPORT, DemoOutcome.FAILED));
    assertThat(RECORDED_EVENTS)
        .allSatisfy(
            event -> {
              assertThat(event.sprintId()).isEqualTo(sprintId);
              assertThat(event.demonstratedBy()).isEqualTo(DEVELOPER_ID);
              assertThat(event.demonstratedAt()).isNotNull();
            });
  }

  // ---- 拒否（何も保存しない・イベントを発行しない） ----

  @Test
  @DisplayName("準備完了（開催中でない）のReviewにデモを記録したとき、409のProblem Detailsとなり、DBは変わらずイベントも発行されない（前置条件）")
  void shouldRejectWhenReviewNotInProgress() throws Exception {
    startAndPrepareReview();
    String searchId = demoTargetIdOf(SEARCH);

    MvcResult result = postDemonstration(searchId, succeededBody(DEVELOPER_ID));
    entityManager.flush();

    assertProblem(result, 409);
    assertNotDemonstratedInDb(SEARCH, "全文検索のデモ");
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("POがデモを記録したとき、403のProblem Detailsとなり、DBは変わらずイベントも発行されない（関連アクター ACT-04）")
  void shouldRejectProductOwner() throws Exception {
    startAndPrepareReviewInProgress();
    String searchId = demoTargetIdOf(SEARCH);

    MvcResult result = postDemonstration(searchId, succeededBody(PO_ID));
    entityManager.flush();

    assertProblem(result, 403);
    assertNotDemonstratedInDb(SEARCH, "全文検索のデモ");
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("準備していないデモ対象のIDを指定したとき、404のProblem Detailsとなりイベントも発行されない（前置条件）")
  void shouldReturnNotFoundForUnknownDemoTarget() throws Exception {
    startAndPrepareReviewInProgress();

    MvcResult result = postDemonstration("999999999", succeededBody(DEVELOPER_ID));
    entityManager.flush();

    assertProblem(result, 404);
    assertNotDemonstratedInDb(SEARCH, "全文検索のデモ");
    assertNotDemonstratedInDb(EXPORT, "CSV出力のデモ");
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("準備の後にデモ対象のSprint Backlog項目が完了でなくなったとき、400のProblem Detailsとなり、DBは変わらない（制約1）")
  void shouldRejectWhenItemNoLongerDone() throws Exception {
    startAndPrepareReviewInProgress();
    String searchId = demoTargetIdOf(SEARCH);
    // @Id の SnowflakeId 列は JdbcTemplate で数値として扱えないため、Sprint と作業の説明で行を特定する
    jdbcTemplate.update(
        "UPDATE undecided_ag.sprint_backlog_items SET status = 'IN_PROGRESS'"
            + " WHERE sprint_id = ? AND work_description = ?",
        sprintId.value(),
        SEARCH_WORK);
    entityManager.clear();

    MvcResult result = postDemonstration(searchId, succeededBody(DEVELOPER_ID));
    entityManager.flush();

    assertProblem(result, 400);
    assertNotDemonstratedInDb(SEARCH, "全文検索のデモ");
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("デモ対象IDが数値でないとき、400のProblem Detailsを返す")
  void shouldRejectNonNumericDemoTargetId() throws Exception {
    startAndPrepareReviewInProgress();

    MvcResult result = postDemonstration("abc", succeededBody(DEVELOPER_ID));

    assertProblem(result, 400);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
