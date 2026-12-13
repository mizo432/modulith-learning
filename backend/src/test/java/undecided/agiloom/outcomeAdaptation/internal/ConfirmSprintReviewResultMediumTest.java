package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;
import undecided.agiloom.outcomeAdaptation.spi.DemoOutcome;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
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
 * Sprint Review結果の確認（UC-SR-014）の統合テスト。
 *
 * <p>実際の Sprint・Sprint Goal・Sprint Backlog 項目と、Sprint Review の準備内容・参加者・デモの記録・フィードバック・対応方針・
 * バックログ候補・既存 Story の変更記録・決定事項を保存し、結果参照 API から照会ポートの実装（sprintExecution 側）と DB から
 * 読み直した記録までを通して確かめる。別の Sprint の Review の記録も保存し、混ざらないことを確かめる。
 *
 * <p>開催中（IN_PROGRESS）・完了（COMPLETED）へ遷移させる API を経由せず、状態は DB の status を直接更新して作る。記録の API は
 * 開催中の状態や権限の照合が必要なため、記録はリポジトリで保存する。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Sprint Review結果確認の統合テスト（UC-SR-014）")
class ConfirmSprintReviewResultMediumTest {

  private static final SnowflakeId PO_ID = SnowflakeId.of(996_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(996_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(996_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime PREPARED_AT = LocalDateTime.of(2026, 12, 11, 15, 0);
  private static final LocalDateTime DEMONSTRATED_AT = LocalDateTime.of(2026, 12, 12, 9, 45);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private SprintGoalRepository sprintGoalRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private SprintReviewRepository sprintReviewRepository;
  @Autowired private ReviewFeedbackRepository reviewFeedbackRepository;
  @Autowired private ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  @Autowired private BacklogCandidateRepository backlogCandidateRepository;
  @Autowired private ExistingStoryChangeRepository existingStoryChangeRepository;
  @Autowired private ReviewDecisionRepository reviewDecisionRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 996_100L;

  private SnowflakeId sprintId;
  private SnowflakeId doneItemId;
  private SnowflakeId todoItemId;
  private SnowflakeId otherSprintId;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
    doneItemId = createBacklogItem(sprintId, TaskStatus.DONE);
    todoItemId = createBacklogItem(sprintId, TaskStatus.TODO);
    createSprintGoal(sprintId);
    otherSprintId = createCompletedSprint();
  }

  // ---- テストデータ ----

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SR結果確認統合テスト用プロダクト")
                .description("UC-SR-014")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR結果確認統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("山田 PO")
            .smEmployeeId(SM_ID)
            .smName("佐藤 SM")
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

  private SnowflakeId createBacklogItem(SnowflakeId targetSprintId, TaskStatus status) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            targetSprintId,
            SnowflakeId.of(nextId++),
            "作業",
            status,
            null,
            CREATED_AT,
            CREATED_AT,
            null));
    return id;
  }

  private void createSprintGoal(SnowflakeId targetSprintId) {
    sprintGoalRepository.save(
        SprintGoal.create(
            SnowflakeId.of(nextId++),
            targetSprintId,
            "検索機能をリリースできる状態にする",
            null,
            CREATED_AT,
            CREATED_AT,
            null));
  }

  private SnowflakeId startReview(SnowflakeId targetSprintId) {
    SnowflakeId reviewId =
        startSprintReviewCommandService.execute(
            new StartSprintReviewCommand(targetSprintId, PO_ID));
    entityManager.flush();
    return reviewId;
  }

  private SprintReview loadReview(SnowflakeId targetSprintId) {
    return sprintReviewRepository.findBySprintId(targetSprintId).orElseThrow();
  }

  /** Sprint Review の状態を DB で直接設定し、1次キャッシュを捨てて次の読み込みで反映させる。 */
  private void setReviewStatus(SnowflakeId targetSprintId, String status) {
    entityManager.flush();
    jdbcTemplate.update(
        "UPDATE undecided_ag.sprint_reviews SET status = ? WHERE sprint_id = ?",
        status,
        targetSprintId.value());
    entityManager.clear();
  }

  private ReviewFeedback saveFeedback(
      SnowflakeId sprintReviewId, String content, LocalDateTime recordedAt) {
    return reviewFeedbackRepository.save(
        ReviewFeedback.record(
            SnowflakeId.of(nextId++),
            sprintReviewId,
            content,
            "顧客 花子",
            null,
            List.of(),
            List.of(),
            PO_ID,
            recordedAt));
  }

  private ReviewFeedbackDisposition saveDisposition(SnowflakeId feedbackId) {
    return reviewFeedbackDispositionRepository.save(
        ReviewFeedbackDisposition.decide(
            SnowflakeId.of(nextId++),
            feedbackId,
            ReviewFeedbackDispositionType.ADD_BACKLOG,
            "複数の顧客が同じ要望を挙げたため",
            null,
            null,
            PO_ID,
            LocalDateTime.of(2026, 12, 12, 14, 0)));
  }

  private BacklogCandidate saveCandidate(SnowflakeId feedbackId, String title) {
    return backlogCandidateRepository.save(
        BacklogCandidate.create(
            SnowflakeId.of(nextId++),
            feedbackId,
            BacklogCandidateType.STORY,
            title,
            null,
            1,
            LocalDateTime.of(2026, 12, 12, 15, 0)));
  }

  private ExistingStoryChange saveStoryChange(SnowflakeId feedbackId, String changeContent) {
    return existingStoryChangeRepository.save(
        ExistingStoryChange.record(
            SnowflakeId.of(nextId++),
            feedbackId,
            new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.STORY, doneItemId),
            changeContent,
            PO_ID,
            LocalDateTime.of(2026, 12, 12, 16, 0)));
  }

  private ReviewDecision saveDecision(SnowflakeId sprintReviewId, String decision, String action) {
    LocalDateTime recordedAt = LocalDateTime.of(2026, 12, 12, 16, 30);
    return reviewDecisionRepository.save(
        ReviewDecision.record(
            SnowflakeId.of(nextId++),
            sprintReviewId,
            decision,
            "ステークホルダー3名が同じ要望を挙げたため",
            null,
            List.of(
                ReviewAction.create(
                    SnowflakeId.of(nextId++),
                    sprintReviewId,
                    action,
                    "鈴木 開発者",
                    LocalDate.of(2026, 12, 20),
                    recordedAt)),
            PO_ID,
            recordedAt));
  }

  /** 保存したこの Sprint の Review の記録（ID）。 */
  private record Recorded(
      SnowflakeId earlyFeedbackId,
      SnowflakeId lateFeedbackId,
      SnowflakeId dispositionId,
      SnowflakeId candidateId,
      SnowflakeId storyChangeId,
      SnowflakeId decisionId) {}

  /**
   * この Sprint の Review を、準備（デモ対象・未完了項目とその理由）・参加者の登録・デモの記録・フィードバック 2 件と各記録を経て
   * 完了させる。フィードバックは、記録日時の遅いものを先に（小さい ID で）保存し、保存順・ID 順と記録日時の順を区別する。
   * 別の Sprint の Review にも、フィードバックと各記録を保存して完了させる。
   */
  private Recorded givenCompletedReviewsWithRecords() {
    SnowflakeId reviewId = startReview(sprintId);
    SprintReview review = loadReview(sprintId);
    SnowflakeId demoTargetId = SnowflakeId.of(nextId++);
    review.prepare(
        "検索機能を完成させた",
        List.of(SprintReviewDemoTarget.create(demoTargetId, "検索機能", "全文検索のデモ", doneItemId)),
        List.of(
            SprintReviewIncompleteItem.create(
                SnowflakeId.of(nextId++), todoItemId, "外部APIの仕様確定待ち")),
        PREPARED_AT);
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(nextId++),
                DEVELOPER_ID,
                "鈴木 開発者",
                ReviewParticipantRole.DEVELOPER,
                PREPARED_AT)),
        PREPARED_AT);
    setReviewStatus(sprintId, "IN_PROGRESS");
    loadReview(sprintId)
        .demonstrate(
            demoTargetId, null, DemoOutcome.SUCCEEDED, "関連度順で検索できた", null, DEMONSTRATED_AT);

    ReviewFeedback late =
        saveFeedback(reviewId, "並び順を関連度順にしてほしい", LocalDateTime.of(2026, 12, 12, 10, 30));
    ReviewFeedback early =
        saveFeedback(reviewId, "検索を速くしてほしい", LocalDateTime.of(2026, 12, 12, 10, 0));
    ReviewFeedbackDisposition disposition = saveDisposition(late.getId());
    BacklogCandidate candidate = saveCandidate(late.getId(), "関連度順の検索");
    ExistingStoryChange change = saveStoryChange(early.getId(), "受入条件に応答時間を追加する");
    ReviewDecision decision = saveDecision(reviewId, "検索結果の並び順は関連度順を既定にする", "関連度の算出方法を確認する");

    SnowflakeId otherReviewId = startReview(otherSprintId);
    ReviewFeedback otherFeedback =
        saveFeedback(otherReviewId, "別Sprintの要望", LocalDateTime.of(2026, 12, 12, 9, 0));
    saveDisposition(otherFeedback.getId());
    saveCandidate(otherFeedback.getId(), "別Sprintの候補");
    saveStoryChange(otherFeedback.getId(), "別Sprintの変更");
    saveDecision(otherReviewId, "別Sprintの決定", "別Sprintのアクション");

    setReviewStatus(sprintId, "COMPLETED");
    setReviewStatus(otherSprintId, "COMPLETED");
    return new Recorded(
        Objects.requireNonNull(early.getId()),
        Objects.requireNonNull(late.getId()),
        Objects.requireNonNull(disposition.getId()),
        Objects.requireNonNull(candidate.getId()),
        Objects.requireNonNull(change.getId()),
        Objects.requireNonNull(decision.getId()));
  }

  private MvcResult getResult(SnowflakeId targetSprintId) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get(
                "/api/v1/sprints/" + targetSprintId.value() + "/sprint-review/result"))
        .andReturn();
  }

  private MvcResult getResults(SnowflakeId... targetSprintIds) throws Exception {
    String[] ids = new String[targetSprintIds.length];
    for (int i = 0; i < targetSprintIds.length; i++) {
      ids[i] = idString(targetSprintIds[i]);
    }
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/sprint-reviews/results").param("sprintIds", ids))
        .andReturn();
  }

  private Map<String, Object> reviewRowInDb(SnowflakeId targetSprintId) {
    return jdbcTemplate.queryForMap(
        "SELECT status, version FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
        targetSprintId.value());
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  // ---- 単一のSprintの結果 ----

  @Test
  @DisplayName("完了したSprint Reviewの結果として、DBから読み直した状態・参加者・デモ対象とデモの成果を返す（基本フロー6・7）")
  void shouldReturnReviewWithParticipantsAndDemoFromDatabase() throws Exception {
    givenCompletedReviewsWithRecords();

    MvcResult result = getResult(sprintId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.sprintReview.sprintId")).isEqualTo(idString(sprintId));
    assertThat(JsonPath.<String>read(json, "$.sprintReview.status")).isEqualTo("COMPLETED");
    assertThat(JsonPath.<List<String>>read(json, "$.sprintReview.participants[*].name"))
        .containsExactly("鈴木 開発者");
    assertThat(JsonPath.<List<String>>read(json, "$.sprintReview.demoTargets[*].sprintBacklogItemId"))
        .containsExactly(idString(doneItemId));
    assertThat(JsonPath.<String>read(json, "$.sprintReview.demoTargets[0].outcome"))
        .isEqualTo("SUCCEEDED");
    assertThat(JsonPath.<String>read(json, "$.sprintReview.demoTargets[0].result"))
        .isEqualTo("関連度順で検索できた");
  }

  @Test
  @DisplayName("完了したSprint Reviewの結果として、照会ポートから得たSprint Goal・達成状況・完了Story・未完了Storyとその理由を返す（基本フロー3〜5）")
  void shouldReturnOutcomeFromSprintExecution() throws Exception {
    givenCompletedReviewsWithRecords();

    String json = getResult(sprintId).getResponse().getContentAsString();

    assertThat(JsonPath.<String>read(json, "$.outcome.sprintGoal"))
        .isEqualTo("検索機能をリリースできる状態にする");
    assertThat(JsonPath.<Integer>read(json, "$.outcome.achievement.plannedCount")).isEqualTo(2);
    assertThat(
            JsonPath.<List<String>>read(json, "$.outcome.completedStories[*].sprintBacklogItemId"))
        .containsExactly(idString(doneItemId));
    assertThat(
            JsonPath.<List<String>>read(json, "$.outcome.incompleteStories[*].sprintBacklogItemId"))
        .containsExactly(idString(todoItemId));
    assertThat(JsonPath.<String>read(json, "$.outcome.incompleteStories[0].reason"))
        .isEqualTo("外部APIの仕様確定待ち");
  }

  @Test
  @DisplayName("フィードバックを、保存順・ID順ではなく記録日時の順で返し、対応方針は決定したフィードバックにだけ付ける（基本フロー8・9、代替フロー8a）")
  void shouldReturnFeedbacksInRecordedOrderWithDispositions() throws Exception {
    Recorded recorded = givenCompletedReviewsWithRecords();

    String json = getResult(sprintId).getResponse().getContentAsString();

    assertThat(JsonPath.<List<String>>read(json, "$.feedbacks[*].feedback.id"))
        .containsExactly(idString(recorded.earlyFeedbackId()), idString(recorded.lateFeedbackId()));
    assertThat(JsonPath.<Object>read(json, "$.feedbacks[0].disposition")).isNull();
    assertThat(JsonPath.<String>read(json, "$.feedbacks[1].disposition.id"))
        .isEqualTo(idString(recorded.dispositionId()));
    assertThat(JsonPath.<String>read(json, "$.feedbacks[1].disposition.feedbackId"))
        .isEqualTo(idString(recorded.lateFeedbackId()));
  }

  @Test
  @DisplayName("バックログ候補・既存Storyの変更記録・決定事項（継続確認事項を含む）は、このSprint Reviewのものだけを返し、別のSprintのReviewの記録を混ぜない（基本フロー10〜12）")
  void shouldReturnOnlyRecordsOfThisReview() throws Exception {
    Recorded recorded = givenCompletedReviewsWithRecords();

    String json = getResult(sprintId).getResponse().getContentAsString();

    assertThat(JsonPath.<List<String>>read(json, "$.backlogCandidates[*].id"))
        .containsExactly(idString(recorded.candidateId()));
    assertThat(JsonPath.<List<String>>read(json, "$.storyChanges[*].id"))
        .containsExactly(idString(recorded.storyChangeId()));
    assertThat(JsonPath.<List<String>>read(json, "$.decisions[*].id"))
        .containsExactly(idString(recorded.decisionId()));
    assertThat(JsonPath.<List<String>>read(json, "$.decisions[0].actions[*].content"))
        .containsExactly("関連度の算出方法を確認する");
  }

  @Test
  @DisplayName("フィードバックも決定事項もなく完了したSprint Reviewでも、200で空の一覧を返す")
  void shouldReturnEmptyRecordsWhenCompletedWithoutRecords() throws Exception {
    startReview(sprintId);
    setReviewStatus(sprintId, "COMPLETED");

    MvcResult result = getResult(sprintId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$.feedbacks")).isEmpty();
    assertThat(JsonPath.<List<Object>>read(json, "$.backlogCandidates")).isEmpty();
    assertThat(JsonPath.<List<Object>>read(json, "$.storyChanges")).isEmpty();
    assertThat(JsonPath.<List<Object>>read(json, "$.decisions")).isEmpty();
  }

  @Test
  @DisplayName("開催中（完了前）のSprint Reviewの結果を確認したとき、409のProblem Detailsを返す（前置条件「Sprint Reviewが完了していること」）")
  void shouldReturnConflictWhenInProgress() throws Exception {
    startReview(sprintId);
    setReviewStatus(sprintId, "IN_PROGRESS");

    assertProblem(getResult(sprintId), 409);
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintの結果を確認したとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    assertProblem(getResult(sprintId), 404);
  }

  @Test
  @DisplayName("結果を確認しても、Sprint Reviewの状態とversionは変わらない（参照のみ）")
  void shouldNotChangeReview() throws Exception {
    givenCompletedReviewsWithRecords();
    Map<String, Object> before = reviewRowInDb(sprintId);

    getResult(sprintId);
    getResults(sprintId, otherSprintId);
    entityManager.flush();

    Map<String, Object> after = reviewRowInDb(sprintId);
    assertThat(after.get("status")).isEqualTo("COMPLETED");
    assertThat(after.get("version")).isEqualTo(before.get("version"));
  }

  // ---- 代替フロー2a 複数のSprint Reviewの比較 ----

  @Test
  @DisplayName("完了した複数のSprintを指定したとき、200で、指定した順の各Sprintの結果を一覧で返す（代替フロー2a）")
  void shouldReturnResultsInGivenOrder() throws Exception {
    Recorded recorded = givenCompletedReviewsWithRecords();

    MvcResult result = getResults(otherSprintId, sprintId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].sprintReview.sprintId"))
        .containsExactly(idString(otherSprintId), idString(sprintId));
    assertThat(JsonPath.<List<String>>read(json, "$[0].decisions[*].decision"))
        .containsExactly("別Sprintの決定");
    assertThat(JsonPath.<List<String>>read(json, "$[1].feedbacks[*].feedback.id"))
        .containsExactly(idString(recorded.earlyFeedbackId()), idString(recorded.lateFeedbackId()));
  }

  @Test
  @DisplayName("複数の結果確認で、完了していないSprint Reviewを含むとき、409のProblem Detailsを返す")
  void resultsShouldReturnConflictWhenAnyReviewNotCompleted() throws Exception {
    startReview(sprintId);
    setReviewStatus(sprintId, "COMPLETED");
    startReview(otherSprintId);
    setReviewStatus(otherSprintId, "IN_PROGRESS");

    assertProblem(getResults(sprintId, otherSprintId), 409);
  }

  @Test
  @DisplayName("複数の結果確認で、Sprint Reviewが存在しないSprintを含むとき、404のProblem Detailsを返す")
  void resultsShouldReturnNotFoundWhenAnyReviewMissing() throws Exception {
    startReview(sprintId);
    setReviewStatus(sprintId, "COMPLETED");

    assertProblem(getResults(sprintId, otherSprintId), 404);
  }
}
