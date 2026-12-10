package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import java.time.LocalDateTime;
import java.util.List;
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
import org.springframework.dao.OptimisticLockingFailureException;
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
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewPrepared;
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
 * Sprint Review準備（UC-SR-002）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint・Sprint Backlog 項目を保存し、準備 API から検証ポートの実装
 * （sprintExecution・productDiscovery 側）、子テーブルへの保存、参照 API、EVT-SR-002 の受信までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, PrepareSprintReviewMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Sprint Review準備の統合テスト（UC-SR-002）")
class PrepareSprintReviewMediumTest {

  static final List<SprintReviewPrepared> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    SprintReviewPreparedRecorder sprintReviewPreparedRecorder() {
      return new SprintReviewPreparedRecorder();
    }
  }

  static class SprintReviewPreparedRecorder {
    @EventListener
    void on(SprintReviewPrepared event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(940_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(940_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(940_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(940_004L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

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
  private long nextId = 950_000L;

  private SnowflakeId sprintId;
  private SnowflakeId doneItemId;
  private SnowflakeId todoItemId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
    doneItemId = createBacklogItem(TaskStatus.DONE, null);
    todoItemId = createBacklogItem(TaskStatus.TODO, null);
    // 論理削除済みの項目は Sprint Backlog に含めない。未完了の理由を求めないことで確かめる
    createBacklogItem(TaskStatus.TODO, CREATED_AT);
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SR準備統合テスト用プロダクト")
                .description("UC-SR-002")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR準備統合テスト用チーム")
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

  private SnowflakeId createBacklogItem(TaskStatus status, @Nullable LocalDateTime deletedAt) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            sprintId,
            SnowflakeId.of(nextId++),
            "作業",
            status,
            null,
            CREATED_AT,
            CREATED_AT,
            deletedAt));
    return id;
  }

  private void startReview() {
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
  }

  private String body(SnowflakeId actorId, String incompleteItems) {
    return """
        {"actorEmployeeId":"%s",
         "summary":"検索機能を完成させた",
         "demoTargets":[{"incrementName":"検索機能","description":"全文検索のデモ","sprintBacklogItemId":"%s"}],
         "incompleteItems":%s,
         "proceedWithoutDemo":false}
        """
        .formatted(actorId.value(), doneItemId.value(), incompleteItems);
  }

  private String validBody(SnowflakeId actorId) {
    return body(
        actorId,
        """
        [{"sprintBacklogItemId":"%s","reason":"外部APIの仕様確定待ち"}]
        """
            .formatted(todoItemId.value()));
  }

  private MvcResult postPreparation(String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/" + sprintId.value() + "/sprint-review/preparation")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult getReview() throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId.value() + "/sprint-review"))
        .andReturn();
  }

  private String statusInDb() {
    return jdbcTemplate.queryForObject(
        "SELECT status FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
        String.class,
        sprintId.value());
  }

  private long countChildRows(String table) {
    Long count =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag."
                + table
                + " c JOIN undecided_ag.sprint_reviews r ON c.sprint_review_id = r.id"
                + " WHERE r.sprint_id = ?",
            Long.class,
            sprintId.value());
    return count == null ? 0L : count;
  }

  @Test
  @DisplayName("開発者が準備APIを呼んだとき、200で準備完了になり、成果・デモ対象・未完了理由がDBに保存される（後置条件1・2）")
  void shouldPersistPreparation() throws Exception {
    startReview();

    MvcResult result = postPreparation(validBody(DEVELOPER_ID));
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の列値を確かめる前に反映する
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.status"))
        .isEqualTo("PREPARED");
    assertThat(statusInDb()).isEqualTo("PREPARED");
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT summary FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
                String.class,
                sprintId.value()))
        .isEqualTo("検索機能を完成させた");
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT c.increment_name, c.description, c.sprint_backlog_item_id"
                    + " FROM undecided_ag.sprint_review_demo_targets c"
                    + " JOIN undecided_ag.sprint_reviews r ON c.sprint_review_id = r.id"
                    + " WHERE r.sprint_id = ?",
                sprintId.value()))
        .singleElement()
        .satisfies(
            row -> {
              assertThat(row.get("increment_name")).isEqualTo("検索機能");
              assertThat(row.get("description")).isEqualTo("全文検索のデモ");
              assertThat(((Number) row.get("sprint_backlog_item_id")).longValue())
                  .isEqualTo(doneItemId.value());
            });
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT c.sprint_backlog_item_id, c.reason"
                    + " FROM undecided_ag.sprint_review_incomplete_items c"
                    + " JOIN undecided_ag.sprint_reviews r ON c.sprint_review_id = r.id"
                    + " WHERE r.sprint_id = ?",
                sprintId.value()))
        .singleElement()
        .satisfies(
            row -> {
              assertThat(((Number) row.get("sprint_backlog_item_id")).longValue())
                  .isEqualTo(todoItemId.value());
              assertThat(row.get("reason")).isEqualTo("外部APIの仕様確定待ち");
            });
  }

  @Test
  @DisplayName("準備した後に参照APIを呼んだとき、DBから読み直した準備内容が返る（UC-SR-002 4a）")
  void shouldReturnPreparationFromQueryApi() throws Exception {
    startReview();
    postPreparation(validBody(DEVELOPER_ID));
    entityManager.flush();
    // 1次キャッシュの値ではなく DB から読み直した値を確かめる
    entityManager.clear();

    MvcResult result = getReview();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("PREPARED");
    assertThat(JsonPath.<String>read(json, "$.summary")).isEqualTo("検索機能を完成させた");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].incrementName")).isEqualTo("検索機能");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].sprintBacklogItemId"))
        .isEqualTo(String.valueOf(doneItemId.value()));
    assertThat(JsonPath.<String>read(json, "$.incompleteItems[0].sprintBacklogItemId"))
        .isEqualTo(String.valueOf(todoItemId.value()));
    assertThat(JsonPath.<String>read(json, "$.incompleteItems[0].reason"))
        .isEqualTo("外部APIの仕様確定待ち");
  }

  @Test
  @DisplayName("準備したとき、SprintReviewPrepared（EVT-SR-002）が1回受信される（後置条件3）")
  void shouldPublishSprintReviewPrepared() throws Exception {
    startReview();

    postPreparation(validBody(SM_ID));

    assertThat(RECORDED_EVENTS)
        .singleElement()
        .satisfies(
            event -> {
              assertThat(event.sprintId()).isEqualTo(sprintId);
              assertThat(event.preparedBy()).isEqualTo(SM_ID);
              assertThat(event.summary()).isEqualTo("検索機能を完成させた");
              assertThat(event.demoTargetIncrementNames()).containsExactly("検索機能");
            });
  }

  @Test
  @DisplayName("チーム外の従業員が準備したとき、403となり、状態・子テーブル・イベントは変わらない")
  void shouldRejectOutsider() throws Exception {
    startReview();

    MvcResult result = postPreparation(validBody(OUTSIDER_ID));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(statusInDb()).isEqualTo("PREPARING");
    assertThat(countChildRows("sprint_review_demo_targets")).isZero();
    assertThat(countChildRows("sprint_review_incomplete_items")).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("未完了の項目に理由がないとき、400となり、状態・子テーブル・イベントは変わらない（制約2）")
  void shouldRejectMissingReason() throws Exception {
    startReview();

    MvcResult result = postPreparation(body(DEVELOPER_ID, "[]"));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(statusInDb()).isEqualTo("PREPARING");
    assertThat(countChildRows("sprint_review_demo_targets")).isZero();
    assertThat(countChildRows("sprint_review_incomplete_items")).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("準備完了のSprint Reviewを再び準備したとき、409となり、最初の準備内容とイベント1件が保たれる")
  void shouldRejectSecondPreparation() throws Exception {
    startReview();
    postPreparation(validBody(DEVELOPER_ID));

    MvcResult result =
        postPreparation(
            validBody(PO_ID).replace("検索機能を完成させた", "2回目の成果"));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT summary FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
                String.class,
                sprintId.value()))
        .isEqualTo("検索機能を完成させた");
    assertThat(countChildRows("sprint_review_demo_targets")).isEqualTo(1L);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintを準備したとき、404となる（前置条件）")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    MvcResult result = postPreparation(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("読み込んだ後に別の更新でversionが進んでいたとき、準備の反映は楽観ロックで拒否される（同時準備）")
  void shouldRejectStaleVersion() {
    startReview();
    entityManager.flush();
    // 別のトランザクションが先に更新したことを、DB の version だけを進めて再現する
    jdbcTemplate.update(
        "UPDATE undecided_ag.sprint_reviews SET version = version + 1 WHERE sprint_id = ?",
        sprintId.value());

    prepareSprintReviewCommandService.execute(
        new PrepareSprintReviewCommand(
            sprintId,
            DEVELOPER_ID,
            null,
            List.of(new PrepareSprintReviewCommand.DemoTarget("検索機能", null, doneItemId)),
            List.of(
                new PrepareSprintReviewCommand.IncompleteItem(todoItemId, "外部APIの仕様確定待ち")),
            false));

    // 楽観ロック違反の後はトランザクションが中断されるため、このテストの最後の操作にする
    assertThatThrownBy(() -> entityManager.flush())
        .isInstanceOfAny(OptimisticLockException.class, OptimisticLockingFailureException.class);
  }
}
