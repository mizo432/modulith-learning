package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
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
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintGoalRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint成果の確認（UC-SR-005）の統合テスト。
 *
 * <p>実際の Sprint・Sprint Goal・Sprint Backlog 項目を保存し、開始・準備 API で作った Sprint Review について、
 * 成果参照 API から照会ポートの実装（sprintExecution 側）と DB から読み直した準備内容までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Sprint成果確認の統合テスト（UC-SR-005）")
class ConfirmSprintOutcomeMediumTest {

  private static final SnowflakeId PO_ID = SnowflakeId.of(990_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(990_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(990_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private SprintGoalRepository sprintGoalRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 991_000L;

  private SnowflakeId sprintId;
  private SnowflakeId doneItemId;
  private SnowflakeId todoItemId;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
    doneItemId = createBacklogItem(TaskStatus.DONE, null);
    todoItemId = createBacklogItem(TaskStatus.TODO, null);
    // 論理削除済みの項目は Sprint Backlog に含めない。計画件数に数えないことで確かめる
    createBacklogItem(TaskStatus.DONE, CREATED_AT);
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SR成果確認統合テスト用プロダクト")
                .description("UC-SR-005")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR成果確認統合テスト用チーム")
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

  private void createSprintGoal(@Nullable LocalDateTime deletedAt) {
    sprintGoalRepository.save(
        SprintGoal.create(
            SnowflakeId.of(nextId++),
            sprintId,
            "検索機能をリリースできる状態にする",
            null,
            CREATED_AT,
            CREATED_AT,
            deletedAt));
  }

  private void startReview() {
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
  }

  private void prepareReview() throws Exception {
    String body =
        """
        {"actorEmployeeId":"%s",
         "summary":"検索機能を完成させた",
         "demoTargets":[{"incrementName":"検索機能","description":"全文検索のデモ","sprintBacklogItemId":"%s"}],
         "incompleteItems":[{"sprintBacklogItemId":"%s","reason":"外部APIの仕様確定待ち"}],
         "proceedWithoutDemo":false}
        """
            .formatted(DEVELOPER_ID.value(), doneItemId.value(), todoItemId.value());
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/sprints/" + sprintId.value() + "/sprint-review/preparation")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    entityManager.flush();
  }

  private MvcResult getOutcome() throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get(
                "/api/v1/sprints/" + sprintId.value() + "/sprint-review/outcome"))
        .andReturn();
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
  }

  @Test
  @DisplayName("準備完了のSprint Reviewの成果を、DBから読み直したSprint Goal・達成状況・完了/未完了Story・インクリメントとして返す（基本フロー2〜4）")
  void shouldReturnOutcomeFromDatabase() throws Exception {
    createSprintGoal(null);
    startReview();
    prepareReview();
    // 1次キャッシュの値ではなく DB から読み直した値を確かめる（遅延読み込みのコレクションも含む）
    entityManager.clear();

    MvcResult result = getOutcome();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.sprintId")).isEqualTo(idString(sprintId));
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("PREPARED");
    assertThat(JsonPath.<String>read(json, "$.sprintGoal")).isEqualTo("検索機能をリリースできる状態にする");
    assertThat(JsonPath.<Integer>read(json, "$.achievement.plannedCount")).isEqualTo(2);
    assertThat(JsonPath.<Integer>read(json, "$.achievement.completedCount")).isEqualTo(1);
    assertThat(JsonPath.<Integer>read(json, "$.achievement.incompleteCount")).isEqualTo(1);
    assertThat(JsonPath.<List<String>>read(json, "$.completedStories[*].sprintBacklogItemId"))
        .containsExactly(idString(doneItemId));
    assertThat(JsonPath.<List<String>>read(json, "$.incompleteStories[*].sprintBacklogItemId"))
        .containsExactly(idString(todoItemId));
    assertThat(JsonPath.<String>read(json, "$.incompleteStories[0].reason"))
        .isEqualTo("外部APIの仕様確定待ち");
    assertThat(JsonPath.<List<String>>read(json, "$.increments[*].sprintBacklogItemId"))
        .containsExactly(idString(doneItemId));
    assertThat(JsonPath.<String>read(json, "$.increments[0].incrementName")).isEqualTo("検索機能");
    assertThat(JsonPath.<Boolean>read(json, "$.hasIncrement")).isTrue();
  }

  @Test
  @DisplayName("準備後にデモ対象の項目が完了でなくなったとき、インクリメントに含めず、hasIncrement=falseを返す（制約1・代替フロー4a）")
  void shouldExcludeDemoTargetNoLongerDone() throws Exception {
    startReview();
    prepareReview();
    // テストのスキーマは Hibernate が生成し、@Id の SnowflakeId 列には変換が効かないため、ID ではなく
    // 対象 Sprint の未削除・完了の項目（doneItemId の 1 件だけ）として更新する
    int updated =
        jdbcTemplate.update(
            "UPDATE undecided_ag.sprint_backlog_items SET status = 'IN_PROGRESS'"
                + " WHERE sprint_id = ? AND status = 'DONE' AND deleted_at IS NULL",
            sprintId.value());
    assertThat(updated).isEqualTo(1);
    entityManager.clear();

    MvcResult result = getOutcome();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$.increments")).isEmpty();
    assertThat(JsonPath.<Boolean>read(json, "$.hasIncrement")).isFalse();
    assertThat(JsonPath.<List<Object>>read(json, "$.completedStories")).isEmpty();
    assertThat(JsonPath.<Integer>read(json, "$.achievement.incompleteCount")).isEqualTo(2);
  }

  @Test
  @DisplayName("Sprint Goalが論理削除済みのとき、sprintGoalはnullで返す")
  void shouldReturnNullGoalWhenDeleted() throws Exception {
    createSprintGoal(CREATED_AT);
    startReview();
    prepareReview();
    entityManager.clear();

    MvcResult result = getOutcome();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.sprintGoal"))
        .isNull();
  }

  @Test
  @DisplayName("開始直後（準備中）のSprint Reviewの成果を確認したとき、409のProblem Detailsを返す（前置条件 UC-SR-002 完了）")
  void shouldReturnConflictWhenNotPrepared() throws Exception {
    startReview();

    MvcResult result = getOutcome();

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintの成果を確認したとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    MvcResult result = getOutcome();

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("成果を確認しても、Sprint Reviewの状態は変わらない（参照のみ、コマンドと混ぜない）")
  void shouldNotChangeStatus() throws Exception {
    startReview();
    prepareReview();

    getOutcome();
    entityManager.flush();

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT status FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
                String.class,
                sprintId.value()))
        .isEqualTo("PREPARED");
  }
}
