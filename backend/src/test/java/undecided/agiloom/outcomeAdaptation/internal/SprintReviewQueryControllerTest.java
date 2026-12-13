package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;
import undecided.agiloom.outcomeAdaptation.spi.DemoOutcome;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgenda;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoal;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintReviewQueryControllerのテスト（UC-SR-001 代替フロー2a 現在の状態を表示する、UC-SR-014 Sprint Review結果を確認する）")
class SprintReviewQueryControllerTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);

  @Mock private SprintReviewQueryService sprintReviewQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new SprintReviewQueryController(sprintReviewQueryService))
            .setControllerAdvice(new SprintReviewExceptionHandler())
            .build();
  }

  private MvcResult get(String sprintId) throws Exception {
    return mockMvc
        .perform(MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId + "/sprint-review"))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("開始済みのとき、200で現在のSprint Reviewの状態を返す（IDは文字列）")
  void shouldReturnCurrentSprintReview() throws Exception {
    SprintReview review =
        SprintReview.start(
            SnowflakeId.of(7001L),
            SPRINT_ID,
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    when(sprintReviewQueryService.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"7001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"status\":\"PREPARING\"")
        .contains("\"reviewDate\":\"2026-12-10\"");
  }

  @Test
  @DisplayName("準備済みのとき、200で準備内容（成果・デモ対象・未完了Storyとその理由）を返す（UC-SR-002 4a）")
  void shouldReturnPreparation() throws Exception {
    SprintReview review =
        SprintReview.start(
            SnowflakeId.of(7001L),
            SPRINT_ID,
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    review.prepare(
        "検索機能を完成させた",
        List.of(
            SprintReviewDemoTarget.create(
                SnowflakeId.of(9001L), "検索機能", "全文検索のデモ", SnowflakeId.of(3001L))),
        List.of(
            SprintReviewIncompleteItem.create(
                SnowflakeId.of(9002L), SnowflakeId.of(3002L), "外部APIの仕様確定待ち")),
        LocalDateTime.of(2026, 12, 11, 15, 0));
    when(sprintReviewQueryService.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("PREPARED");
    assertThat(JsonPath.<String>read(json, "$.summary")).isEqualTo("検索機能を完成させた");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].incrementName")).isEqualTo("検索機能");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].sprintBacklogItemId"))
        .isEqualTo("3001");
    assertThat(JsonPath.<String>read(json, "$.incompleteItems[0].sprintBacklogItemId"))
        .isEqualTo("3002");
    assertThat(JsonPath.<String>read(json, "$.incompleteItems[0].reason"))
        .isEqualTo("外部APIの仕様確定待ち");
  }

  @Test
  @DisplayName("参加者を登録済みのとき、200で参加者（ID・従業員IDは文字列、名前、役割）を返す（UC-SR-003 代替フロー2a・基本フロー6）")
  void shouldReturnParticipants() throws Exception {
    SprintReview review =
        SprintReview.start(
            SnowflakeId.of(7001L),
            SPRINT_ID,
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    LocalDateTime registeredAt = LocalDateTime.of(2026, 12, 12, 10, 0);
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L),
                SnowflakeId.of(8003L),
                "鈴木 開発者",
                ReviewParticipantRole.DEVELOPER,
                registeredAt)),
        registeredAt);
    when(sprintReviewQueryService.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.participants[0].id")).isEqualTo("9101");
    assertThat(JsonPath.<String>read(json, "$.participants[0].employeeId")).isEqualTo("8003");
    assertThat(JsonPath.<String>read(json, "$.participants[0].name")).isEqualTo("鈴木 開発者");
    assertThat(JsonPath.<String>read(json, "$.participants[0].role")).isEqualTo("DEVELOPER");
  }

  @Test
  @DisplayName("Sprint Reviewが未開始のとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    when(sprintReviewQueryService.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    MvcResult result = get("1001");

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("Sprint IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    MvcResult result = get("abc");

    assertProblem(result, 400);
    verifyNoInteractions(sprintReviewQueryService);
  }

  // ---- UC-SR-004 Review議題を設定する ----

  @Test
  @DisplayName("議題が未設定のとき、agendaItemsは空のリストで返る（既存の応答に項目を追加するだけ）")
  void shouldReturnEmptyAgendaWhenNotSet() throws Exception {
    SprintReview review =
        SprintReview.start(
            SnowflakeId.of(7001L),
            SPRINT_ID,
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    when(sprintReviewQueryService.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$.agendaItems"))
        .isEmpty();
  }

  @Test
  @DisplayName("議題が設定済みのとき、200で議題を順序の昇順で返す（IDは文字列、区分はコード値）")
  void shouldReturnAgendaInDisplayOrder() throws Exception {
    LocalDateTime setAt = LocalDateTime.of(2026, 12, 11, 15, 0);
    SprintReview review =
        SprintReview.start(
            SnowflakeId.of(7001L),
            SPRINT_ID,
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    review.setAgenda(
        List.of(
            ReviewAgenda.create(
                SnowflakeId.of(9002L), ReviewAgendaType.INCREMENT_DEMO, "成果デモ", 2, null, setAt),
            ReviewAgenda.create(
                SnowflakeId.of(9001L),
                ReviewAgendaType.SPRINT_GOAL_CHECK,
                "Sprint Goalの確認",
                1,
                "ゴールの達成度",
                setAt)),
        setAt);
    when(sprintReviewQueryService.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));

    MvcResult result = get("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$.agendaItems[*].id"))
        .containsExactly("9001", "9002");
    assertThat(JsonPath.<List<String>>read(json, "$.agendaItems[*].agendaType"))
        .containsExactly("SPRINT_GOAL_CHECK", "INCREMENT_DEMO");
    assertThat(JsonPath.<List<String>>read(json, "$.agendaItems[*].title"))
        .containsExactly("Sprint Goalの確認", "成果デモ");
    assertThat(JsonPath.<List<Integer>>read(json, "$.agendaItems[*].displayOrder"))
        .containsExactly(1, 2);
    assertThat(JsonPath.<String>read(json, "$.agendaItems[0].description")).isEqualTo("ゴールの達成度");
    assertThat(JsonPath.<Object>read(json, "$.agendaItems[1].description")).isNull();
  }

  // ---- UC-SR-005 Sprint成果を確認する ----

  private static final SnowflakeId DONE_DEMO_ITEM_ID = SnowflakeId.of(3001L);
  private static final SnowflakeId INCOMPLETE_ITEM_ID = SnowflakeId.of(3002L);
  private static final SnowflakeId DONE_ITEM_ID = SnowflakeId.of(3003L);
  private static final SnowflakeId REOPENED_DEMO_ITEM_ID = SnowflakeId.of(3004L);

  private MvcResult getOutcome(String sprintId) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId + "/sprint-review/outcome"))
        .andReturn();
  }

  private static SprintReview preparedReview(
      List<SprintReviewDemoTarget> demoTargets, List<SprintReviewIncompleteItem> incompleteItems) {
    SprintReview review =
        SprintReview.start(
            SnowflakeId.of(7001L),
            SPRINT_ID,
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    review.prepare(
        "検索機能を完成させた", demoTargets, incompleteItems, LocalDateTime.of(2026, 12, 11, 15, 0));
    return review;
  }

  /**
   * 完了（デモ対象）・未完了（理由あり）・完了（デモ対象外）・準備後に完了でなくなったデモ対象の 4 項目を持つ成果。
   */
  private static SprintOutcome mixedOutcome() {
    SprintReview review =
        preparedReview(
            List.of(
                SprintReviewDemoTarget.create(
                    SnowflakeId.of(9001L), "検索機能", "全文検索のデモ", DONE_DEMO_ITEM_ID),
                SprintReviewDemoTarget.create(
                    SnowflakeId.of(9003L), "通知機能", null, REOPENED_DEMO_ITEM_ID)),
            List.of(
                SprintReviewIncompleteItem.create(
                    SnowflakeId.of(9002L), INCOMPLETE_ITEM_ID, "外部APIの仕様確定待ち")));
    return new SprintOutcome(
        review,
        new ReviewSprintGoal(SnowflakeId.of(4001L), "検索機能をリリースできる状態にする"),
        List.of(
            new ReviewSprintBacklogItem(DONE_DEMO_ITEM_ID, true),
            new ReviewSprintBacklogItem(INCOMPLETE_ITEM_ID, false),
            new ReviewSprintBacklogItem(DONE_ITEM_ID, true),
            new ReviewSprintBacklogItem(REOPENED_DEMO_ITEM_ID, false)));
  }

  @Test
  @DisplayName("準備完了のとき、200でSprint Review・対象Sprint（IDは文字列）・状態・Sprint Goalを返す（基本フロー2）")
  void outcomeShouldReturnReviewAndSprintGoal() throws Exception {
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(mixedOutcome()));

    MvcResult result = getOutcome("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.sprintReviewId")).isEqualTo("7001");
    assertThat(JsonPath.<String>read(json, "$.sprintId")).isEqualTo("1001");
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("PREPARED");
    assertThat(JsonPath.<String>read(json, "$.sprintGoal")).isEqualTo("検索機能をリリースできる状態にする");
  }

  @Test
  @DisplayName("達成状況として、計画（Sprint Backlog全件）・完了件数・未完了件数を返す（基本フロー2・制約3 計画と実際の比較）")
  void outcomeShouldReturnAchievementCounts() throws Exception {
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(mixedOutcome()));

    String json = getOutcome("1001").getResponse().getContentAsString();

    assertThat(JsonPath.<Integer>read(json, "$.achievement.plannedCount")).isEqualTo(4);
    assertThat(JsonPath.<Integer>read(json, "$.achievement.completedCount")).isEqualTo(2);
    assertThat(JsonPath.<Integer>read(json, "$.achievement.incompleteCount")).isEqualTo(2);
  }

  @Test
  @DisplayName("完了Storyには完了の項目だけを返し、未完了の項目を完了扱いにしない（基本フロー3・制約2）")
  void outcomeShouldReturnOnlyDoneItemsAsCompletedStories() throws Exception {
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(mixedOutcome()));

    String json = getOutcome("1001").getResponse().getContentAsString();

    assertThat(JsonPath.<List<String>>read(json, "$.completedStories[*].sprintBacklogItemId"))
        .containsExactly("3001", "3003");
  }

  @Test
  @DisplayName("未完了Storyには未完了の項目を、準備時に記録した理由とともに返す。理由が記録されていない項目の理由はnull（代替フロー3a）")
  void outcomeShouldReturnIncompleteStoriesWithReason() throws Exception {
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(mixedOutcome()));

    String json = getOutcome("1001").getResponse().getContentAsString();

    assertThat(JsonPath.<List<String>>read(json, "$.incompleteStories[*].sprintBacklogItemId"))
        .containsExactly("3002", "3004");
    assertThat(JsonPath.<String>read(json, "$.incompleteStories[0].reason"))
        .isEqualTo("外部APIの仕様確定待ち");
    assertThat(JsonPath.<Object>read(json, "$.incompleteStories[1].reason")).isNull();
  }

  @Test
  @DisplayName("完成したインクリメントには、デモ対象のうち現在も完了の項目だけを返す（基本フロー4・制約1 DoDを満たさない作業を含めない）")
  void outcomeShouldReturnOnlyDoneDemoTargetsAsIncrements() throws Exception {
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(mixedOutcome()));

    String json = getOutcome("1001").getResponse().getContentAsString();

    assertThat(JsonPath.<List<String>>read(json, "$.increments[*].sprintBacklogItemId"))
        .containsExactly("3001");
    assertThat(JsonPath.<String>read(json, "$.increments[0].id")).isEqualTo("9001");
    assertThat(JsonPath.<String>read(json, "$.increments[0].incrementName")).isEqualTo("検索機能");
    assertThat(JsonPath.<String>read(json, "$.increments[0].description")).isEqualTo("全文検索のデモ");
    assertThat(JsonPath.<Boolean>read(json, "$.hasIncrement")).isTrue();
  }

  @Test
  @DisplayName("完成したインクリメントがないとき、空のincrementsとhasIncrement=falseを返す（代替フロー4a）")
  void outcomeShouldNotifyNoIncrement() throws Exception {
    SprintOutcome outcome =
        new SprintOutcome(
            preparedReview(
                List.of(),
                List.of(
                    SprintReviewIncompleteItem.create(
                        SnowflakeId.of(9002L), INCOMPLETE_ITEM_ID, "外部APIの仕様確定待ち"))),
            null,
            List.of(
                new ReviewSprintBacklogItem(DONE_ITEM_ID, true),
                new ReviewSprintBacklogItem(INCOMPLETE_ITEM_ID, false)));
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(outcome));

    MvcResult result = getOutcome("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$.increments")).isEmpty();
    assertThat(JsonPath.<Boolean>read(json, "$.hasIncrement")).isFalse();
    assertThat(JsonPath.<List<String>>read(json, "$.completedStories[*].sprintBacklogItemId"))
        .containsExactly("3003");
  }

  @Test
  @DisplayName("Sprint Goalが未設定のとき、sprintGoalはnullで返す（INF-SR-01 Sprint Goalは任意）")
  void outcomeShouldReturnNullSprintGoalWhenNotSet() throws Exception {
    SprintOutcome outcome = new SprintOutcome(preparedReview(List.of(), List.of()), null, List.of());
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(outcome));

    MvcResult result = getOutcome("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.sprintGoal")).isNull();
    assertThat(JsonPath.<Integer>read(json, "$.achievement.plannedCount")).isZero();
  }

  @Test
  @DisplayName("成果確認でSprint Reviewが未開始のとき、404のProblem Detailsを返す")
  void outcomeShouldReturnNotFoundWhenNotStarted() throws Exception {
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertProblem(getOutcome("1001"), 404);
  }

  @Test
  @DisplayName("成果確認でSprint IDが数値でないとき、400のProblem Detailsを返し、サービスを呼ばない")
  void outcomeShouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    assertProblem(getOutcome("abc"), 400);
    verifyNoInteractions(sprintReviewQueryService);
  }

  @Test
  @DisplayName("成果確認でSprint Reviewが準備前のとき、409のProblem Detailsを返す（前置条件 UC-SR-002 完了）")
  void outcomeShouldReturnConflictWhenNotPrepared() throws Exception {
    when(sprintReviewQueryService.findOutcomeBySprintId(SPRINT_ID))
        .thenThrow(new IllegalStateException("Sprint Review is not prepared"));

    assertProblem(getOutcome("1001"), 409);
  }

  // ---- UC-SR-008 基本フロー2 未分類のフィードバック一覧 ----

  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 15);

  private MvcResult getUnclassifiedFeedbacks(String sprintId) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get(
                "/api/v1/sprints/" + sprintId + "/sprint-review/feedbacks/unclassified"))
        .andReturn();
  }

  private static ReviewFeedback unclassifiedFeedback(long id, String content) {
    return ReviewFeedback.record(
        SnowflakeId.of(id),
        SnowflakeId.of(7001L),
        content,
        "顧客 花子",
        "次のSprintで検討",
        List.of(
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L))),
        List.of("https://example.com/slides.pdf"),
        SnowflakeId.of(8501L),
        RECORDED_AT);
  }

  @Test
  @DisplayName("未分類のフィードバック一覧を、サービスが返した順に内容・発言者・補足・関連・添付資料とともに返す（基本フロー2・4、IDは文字列）")
  void shouldReturnUnclassifiedFeedbacks() throws Exception {
    when(sprintReviewQueryService.findUnclassifiedFeedbacksBySprintId(SPRINT_ID))
        .thenReturn(
            Optional.of(
                List.of(unclassifiedFeedback(9501L, "要望A"), unclassifiedFeedback(9502L, "要望B"))));

    MvcResult result = getUnclassifiedFeedbacks("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].id")).containsExactly("9501", "9502");
    assertThat(JsonPath.<List<String>>read(json, "$[*].content")).containsExactly("要望A", "要望B");
    assertThat(JsonPath.<String>read(json, "$[0].speaker")).isEqualTo("顧客 花子");
    assertThat(JsonPath.<String>read(json, "$[0].supplement")).isEqualTo("次のSprintで検討");
    assertThat(JsonPath.<List<String>>read(json, "$[0].relatedItems[*].type"))
        .containsExactly("STORY");
    assertThat(JsonPath.<List<String>>read(json, "$[0].relatedItems[*].itemId"))
        .containsExactly("3001");
    assertThat(JsonPath.<List<String>>read(json, "$[0].attachments"))
        .containsExactly("https://example.com/slides.pdf");
    Map<String, Object> first = JsonPath.read(json, "$[0]");
    assertThat(first.get("category")).isNull();
  }

  @Test
  @DisplayName("未分類のフィードバックがないとき、200で空の一覧を返す")
  void shouldReturnEmptyWhenNoUnclassifiedFeedback() throws Exception {
    when(sprintReviewQueryService.findUnclassifiedFeedbacksBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(List.of()));

    MvcResult result = getUnclassifiedFeedbacks("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、未分類のフィードバック一覧は404のProblem Detailsを返す")
  void unclassifiedFeedbacksShouldReturnNotFoundWhenNotStarted() throws Exception {
    when(sprintReviewQueryService.findUnclassifiedFeedbacksBySprintId(SPRINT_ID))
        .thenReturn(Optional.empty());

    assertProblem(getUnclassifiedFeedbacks("1001"), 404);
  }

  @Test
  @DisplayName("未分類のフィードバック一覧でSprint IDが数値でないとき、400のProblem Detailsを返し、サービスを呼ばない")
  void unclassifiedFeedbacksShouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    assertProblem(getUnclassifiedFeedbacks("abc"), 400);
    verifyNoInteractions(sprintReviewQueryService);
  }

  // ---- UC-SR-009 基本フロー2 未評価（対応方針が未決定）のフィードバック一覧 ----

  private MvcResult getUndecidedFeedbacks(String sprintId) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get(
                "/api/v1/sprints/" + sprintId + "/sprint-review/feedbacks/undecided"))
        .andReturn();
  }

  @Test
  @DisplayName("未評価のフィードバック一覧を、サービスが返した順に内容・補足・関連・添付資料とともに返す（UC-SR-009 基本フロー2・3、IDは文字列）")
  void shouldReturnUndecidedFeedbacks() throws Exception {
    when(sprintReviewQueryService.findUndecidedFeedbacksBySprintId(SPRINT_ID))
        .thenReturn(
            Optional.of(
                List.of(unclassifiedFeedback(9502L, "要望B"), unclassifiedFeedback(9501L, "要望A"))));

    MvcResult result = getUndecidedFeedbacks("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].id")).containsExactly("9502", "9501");
    assertThat(JsonPath.<List<String>>read(json, "$[*].content")).containsExactly("要望B", "要望A");
    assertThat(JsonPath.<String>read(json, "$[0].supplement")).isEqualTo("次のSprintで検討");
    assertThat(JsonPath.<List<String>>read(json, "$[0].relatedItems[*].itemId"))
        .containsExactly("3001");
    assertThat(JsonPath.<List<String>>read(json, "$[0].attachments"))
        .containsExactly("https://example.com/slides.pdf");
  }

  @Test
  @DisplayName("未評価のフィードバックがないとき、200で空の一覧を返す")
  void shouldReturnEmptyWhenNoUndecidedFeedback() throws Exception {
    when(sprintReviewQueryService.findUndecidedFeedbacksBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(List.of()));

    MvcResult result = getUndecidedFeedbacks("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、未評価のフィードバック一覧は404のProblem Detailsを返す")
  void undecidedFeedbacksShouldReturnNotFoundWhenNotStarted() throws Exception {
    when(sprintReviewQueryService.findUndecidedFeedbacksBySprintId(SPRINT_ID))
        .thenReturn(Optional.empty());

    assertProblem(getUndecidedFeedbacks("1001"), 404);
  }

  @Test
  @DisplayName("未評価のフィードバック一覧でSprint IDが数値でないとき、400のProblem Detailsを返し、サービスを呼ばない")
  void undecidedFeedbacksShouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    assertProblem(getUndecidedFeedbacks("abc"), 400);
    verifyNoInteractions(sprintReviewQueryService);
  }

  // ---- UC-SR-014 Sprint Review結果を確認する ----

  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final LocalDateTime DEMONSTRATED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final LocalDateTime ENDED_AT = LocalDateTime.of(2026, 12, 12, 17, 0);

  private MvcResult getResult(String sprintId) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId + "/sprint-review/result"))
        .andReturn();
  }

  private MvcResult getResults(String... sprintIds) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/sprint-reviews/results").param("sprintIds", sprintIds))
        .andReturn();
  }

  /**
   * 準備（デモ対象・未完了項目とその理由）・参加者の登録・デモの記録を経て、終了（UC-SR-013）で完了した Sprint Review。
   */
  private static SprintReview completedReview() {
    SprintReview review =
        preparedReview(
            List.of(
                SprintReviewDemoTarget.create(
                    SnowflakeId.of(9001L), "検索機能", "全文検索のデモ", DONE_DEMO_ITEM_ID)),
            List.of(
                SprintReviewIncompleteItem.create(
                    SnowflakeId.of(9002L), INCOMPLETE_ITEM_ID, "外部APIの仕様確定待ち")));
    LocalDateTime registeredAt = LocalDateTime.of(2026, 12, 11, 16, 0);
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L),
                SnowflakeId.of(8003L),
                "鈴木 開発者",
                ReviewParticipantRole.DEVELOPER,
                registeredAt)),
        registeredAt);
    // 現在の公開操作では開催中へ遷移できないため、状態だけを直接設定する
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
    review.demonstrate(
        SnowflakeId.of(9001L), null, DemoOutcome.SUCCEEDED, "関連度順で検索できた", null, DEMONSTRATED_AT);
    review.end(ENDED_AT);
    return review;
  }

  private static ReviewFeedbackDisposition dispositionOf(SnowflakeId feedbackId) {
    return ReviewFeedbackDisposition.decide(
        SnowflakeId.of(9601L),
        feedbackId,
        ReviewFeedbackDispositionType.ADD_BACKLOG,
        "複数の顧客が同じ要望を挙げたため",
        null,
        null,
        SnowflakeId.of(8001L),
        LocalDateTime.of(2026, 12, 12, 14, 0));
  }

  /**
   * 完了した Sprint Review の結果。フィードバックは 2 件で、1 件目（9501）だけ対応方針が決定済み。
   */
  private static SprintReviewResult completedResult() {
    SprintReview review = completedReview();
    ReviewFeedback first = unclassifiedFeedback(9501L, "要望A");
    ReviewFeedback second = unclassifiedFeedback(9502L, "要望B");
    LocalDateTime recordedAt = LocalDateTime.of(2026, 12, 12, 11, 0);
    return new SprintReviewResult(
        new SprintOutcome(
            review,
            new ReviewSprintGoal(SnowflakeId.of(4001L), "検索機能をリリースできる状態にする"),
            List.of(
                new ReviewSprintBacklogItem(DONE_DEMO_ITEM_ID, true),
                new ReviewSprintBacklogItem(INCOMPLETE_ITEM_ID, false))),
        List.of(first, second),
        Map.of(first.getId(), dispositionOf(first.getId())),
        List.of(
            BacklogCandidate.create(
                SnowflakeId.of(9701L),
                first.getId(),
                BacklogCandidateType.STORY,
                "関連度順の検索",
                null,
                1,
                LocalDateTime.of(2026, 12, 12, 15, 0))),
        List.of(
            ReviewDecision.record(
                SnowflakeId.of(9901L),
                review.getId(),
                "検索結果の並び順は関連度順を既定にする",
                "ステークホルダー3名が同じ要望を挙げたため",
                null,
                List.of(
                    ReviewAction.create(
                        SnowflakeId.of(9911L),
                        review.getId(),
                        "関連度の算出方法を確認する",
                        "鈴木 開発者",
                        LocalDate.of(2026, 12, 20),
                        recordedAt)),
                SnowflakeId.of(8001L),
                recordedAt)),
        List.of(
            ExistingStoryChange.record(
                SnowflakeId.of(9801L),
                second.getId(),
                new ReviewFeedbackRelatedItem(
                    ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L)),
                "受入条件に並び順を追加する",
                SnowflakeId.of(8001L),
                LocalDateTime.of(2026, 12, 12, 16, 0))));
  }

  /** 記録のない、完了した Sprint Review の結果。 */
  private static SprintReviewResult emptyCompletedResult(SnowflakeId reviewId, SnowflakeId sprintId) {
    SprintReview review =
        SprintReview.start(
            reviewId, sprintId, LocalDate.of(2026, 12, 10), LocalDateTime.of(2026, 12, 10, 9, 30));
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.COMPLETED);
    return new SprintReviewResult(
        new SprintOutcome(review, null, List.of()),
        List.of(),
        Map.of(),
        List.of(),
        List.of(),
        List.of());
  }

  @Test
  @DisplayName("完了したとき、200で完了したSprint Review（IDは文字列）・参加者・デモ対象とデモの成果を返す（基本フロー6・7）")
  void resultShouldReturnReviewWithParticipantsAndDemo() throws Exception {
    when(sprintReviewQueryService.findResultBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(completedResult()));

    MvcResult result = getResult("1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.sprintReview.id")).isEqualTo("7001");
    assertThat(JsonPath.<String>read(json, "$.sprintReview.sprintId")).isEqualTo("1001");
    assertThat(JsonPath.<String>read(json, "$.sprintReview.status")).isEqualTo("COMPLETED");
    assertThat(JsonPath.<List<String>>read(json, "$.sprintReview.participants[*].name"))
        .containsExactly("鈴木 開発者");
    assertThat(JsonPath.<String>read(json, "$.sprintReview.participants[0].role"))
        .isEqualTo("DEVELOPER");
    assertThat(JsonPath.<String>read(json, "$.sprintReview.demoTargets[0].incrementName"))
        .isEqualTo("検索機能");
    assertThat(JsonPath.<String>read(json, "$.sprintReview.demoTargets[0].outcome"))
        .isEqualTo("SUCCEEDED");
    assertThat(JsonPath.<String>read(json, "$.sprintReview.demoTargets[0].result"))
        .isEqualTo("関連度順で検索できた");
    assertThat(JsonPath.<Object>read(json, "$.sprintReview.demoTargets[0].demonstratedAt"))
        .isNotNull();
  }

  @Test
  @DisplayName("完了したとき、Sprint Goal・達成状況（計画と実績）・完了Story・未完了Storyとその理由を返す（基本フロー3〜5）")
  void resultShouldReturnOutcome() throws Exception {
    when(sprintReviewQueryService.findResultBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(completedResult()));

    String json = getResult("1001").getResponse().getContentAsString();

    assertThat(JsonPath.<String>read(json, "$.outcome.sprintGoal"))
        .isEqualTo("検索機能をリリースできる状態にする");
    assertThat(JsonPath.<Integer>read(json, "$.outcome.achievement.plannedCount")).isEqualTo(2);
    assertThat(JsonPath.<Integer>read(json, "$.outcome.achievement.completedCount")).isEqualTo(1);
    assertThat(JsonPath.<Integer>read(json, "$.outcome.achievement.incompleteCount")).isEqualTo(1);
    assertThat(
            JsonPath.<List<String>>read(json, "$.outcome.completedStories[*].sprintBacklogItemId"))
        .containsExactly("3001");
    assertThat(
            JsonPath.<List<String>>read(json, "$.outcome.incompleteStories[*].sprintBacklogItemId"))
        .containsExactly("3002");
    assertThat(JsonPath.<String>read(json, "$.outcome.incompleteStories[0].reason"))
        .isEqualTo("外部APIの仕様確定待ち");
  }

  @Test
  @DisplayName("完了したとき、フィードバックをサービスが返した順で返し、各フィードバックにその対応方針を付ける。未決定のフィードバックの対応方針はnull（基本フロー8・9）")
  void resultShouldReturnFeedbacksWithTheirDispositions() throws Exception {
    when(sprintReviewQueryService.findResultBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(completedResult()));

    String json = getResult("1001").getResponse().getContentAsString();

    assertThat(JsonPath.<List<String>>read(json, "$.feedbacks[*].feedback.id"))
        .containsExactly("9501", "9502");
    assertThat(JsonPath.<List<String>>read(json, "$.feedbacks[*].feedback.content"))
        .containsExactly("要望A", "要望B");
    assertThat(JsonPath.<String>read(json, "$.feedbacks[0].disposition.feedbackId"))
        .isEqualTo("9501");
    assertThat(JsonPath.<String>read(json, "$.feedbacks[0].disposition.disposition"))
        .isEqualTo("ADD_BACKLOG");
    assertThat(JsonPath.<Object>read(json, "$.feedbacks[1].disposition")).isNull();
  }

  @Test
  @DisplayName("完了したとき、作成されたバックログ候補・決定事項と継続確認事項・既存Storyの変更記録を返す（基本フロー10〜12）")
  void resultShouldReturnCandidatesDecisionsAndStoryChanges() throws Exception {
    when(sprintReviewQueryService.findResultBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(completedResult()));

    String json = getResult("1001").getResponse().getContentAsString();

    assertThat(JsonPath.<List<String>>read(json, "$.backlogCandidates[*].id"))
        .containsExactly("9701");
    assertThat(JsonPath.<String>read(json, "$.backlogCandidates[0].feedbackId")).isEqualTo("9501");
    assertThat(JsonPath.<List<String>>read(json, "$.decisions[*].id")).containsExactly("9901");
    assertThat(JsonPath.<List<String>>read(json, "$.decisions[0].actions[*].id"))
        .containsExactly("9911");
    assertThat(JsonPath.<List<String>>read(json, "$.decisions[0].actions[*].content"))
        .containsExactly("関連度の算出方法を確認する");
    assertThat(JsonPath.<List<String>>read(json, "$.storyChanges[*].id")).containsExactly("9801");
    assertThat(JsonPath.<String>read(json, "$.storyChanges[0].changeContent"))
        .isEqualTo("受入条件に並び順を追加する");
  }

  @Test
  @DisplayName("結果確認でSprint Reviewが存在しないとき、404のProblem Detailsを返す")
  void resultShouldReturnNotFoundWhenNotStarted() throws Exception {
    when(sprintReviewQueryService.findResultBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertProblem(getResult("1001"), 404);
  }

  @Test
  @DisplayName("結果確認でSprint Reviewが完了していないとき、409のProblem Detailsを返す（前置条件「Sprint Reviewが完了していること」）")
  void resultShouldReturnConflictWhenNotCompleted() throws Exception {
    when(sprintReviewQueryService.findResultBySprintId(SPRINT_ID))
        .thenThrow(new IllegalStateException("Sprint Review is not completed"));

    assertProblem(getResult("1001"), 409);
  }

  @Test
  @DisplayName("結果確認でSprint IDが数値でないとき、400のProblem Detailsを返し、サービスを呼ばない")
  void resultShouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    assertProblem(getResult("abc"), 400);
    verifyNoInteractions(sprintReviewQueryService);
  }

  // ---- UC-SR-014 代替フロー2a 複数のSprint Reviewの比較 ----

  @Test
  @DisplayName("複数のSprintを指定したとき、200で、指定した順の各Sprintの結果を単一の結果と同じ形の一覧で返す（代替フロー2a）")
  void resultsShouldReturnResultsInGivenOrder() throws Exception {
    when(sprintReviewQueryService.findResultsBySprintIds(List.of(OTHER_SPRINT_ID, SPRINT_ID)))
        .thenReturn(
            List.of(emptyCompletedResult(SnowflakeId.of(7002L), OTHER_SPRINT_ID), completedResult()));

    MvcResult result = getResults("1002", "1001");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].sprintReview.sprintId"))
        .containsExactly("1002", "1001");
    assertThat(JsonPath.<List<String>>read(json, "$[*].outcome.sprintId"))
        .containsExactly("1002", "1001");
    assertThat(JsonPath.<List<Object>>read(json, "$[0].feedbacks")).isEmpty();
    assertThat(JsonPath.<List<String>>read(json, "$[1].feedbacks[*].feedback.id"))
        .containsExactly("9501", "9502");
    assertThat(JsonPath.<String>read(json, "$[1].feedbacks[0].disposition.disposition"))
        .isEqualTo("ADD_BACKLOG");
    assertThat(JsonPath.<List<String>>read(json, "$[1].decisions[0].actions[*].id"))
        .containsExactly("9911");
  }

  @Test
  @DisplayName("複数の結果確認で、Sprint Reviewが存在しないSprintを含むとき、404のProblem Detailsを返す")
  void resultsShouldReturnNotFoundWhenAnyReviewMissing() throws Exception {
    when(sprintReviewQueryService.findResultsBySprintIds(List.of(SPRINT_ID, OTHER_SPRINT_ID)))
        .thenThrow(new EntityNotFoundException("Sprint Review not found for sprint: 1002"));

    assertProblem(getResults("1001", "1002"), 404);
  }

  @Test
  @DisplayName("複数の結果確認で、完了していないSprint Reviewを含むとき、409のProblem Detailsを返す")
  void resultsShouldReturnConflictWhenAnyReviewNotCompleted() throws Exception {
    when(sprintReviewQueryService.findResultsBySprintIds(List.of(SPRINT_ID, OTHER_SPRINT_ID)))
        .thenThrow(new IllegalStateException("Sprint Review is not completed"));

    assertProblem(getResults("1001", "1002"), 409);
  }

  @Test
  @DisplayName("複数の結果確認で、数値でないSprint IDを含むとき、400のProblem Detailsを返し、サービスを呼ばない")
  void resultsShouldReturnBadRequestWhenAnySprintIdNotNumeric() throws Exception {
    assertProblem(getResults("1001", "abc"), 400);
    verifyNoInteractions(sprintReviewQueryService);
  }
}
