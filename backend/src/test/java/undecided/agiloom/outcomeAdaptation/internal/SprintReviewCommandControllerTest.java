package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;
import undecided.agiloom.outcomeAdaptation.spi.DemoOutcome;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgenda;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackCategory;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintReviewCommandControllerのテスト（UC-SR-001 開始、UC-SR-002 準備、UC-SR-003 参加者登録、UC-SR-004 議題設定、UC-SR-006 インクリメントのデモ、UC-SR-007 フィードバック記録、UC-SR-008 フィードバック分類、UC-SR-009 対応方針の決定、UC-SR-010 バックログ候補の作成、UC-SR-011 既存Storyの更新、UC-SR-012 決定事項の記録、UC-SR-013 Sprint Reviewの終了）")
class SprintReviewCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"actorEmployeeId":"8001"}
      """;

  @Mock private StartSprintReviewCommandService startSprintReviewCommandService;
  @Mock private PrepareSprintReviewCommandService prepareSprintReviewCommandService;
  @Mock private RegisterReviewParticipantsCommandService registerReviewParticipantsCommandService;
  @Mock private SetReviewAgendaCommandService setReviewAgendaCommandService;
  @Mock private DemonstrateIncrementCommandService demonstrateIncrementCommandService;
  @Mock private RecordReviewFeedbackCommandService recordReviewFeedbackCommandService;
  @Mock private ClassifyReviewFeedbackCommandService classifyReviewFeedbackCommandService;

  @Mock
  private DecideReviewFeedbackDispositionCommandService decideReviewFeedbackDispositionCommandService;
  @Mock private UpdateExistingStoriesCommandService updateExistingStoriesCommandService;

  @Mock private CreateBacklogCandidateCommandService createBacklogCandidateCommandService;
  @Mock private EndSprintReviewCommandService endSprintReviewCommandService;
  @Mock private RecordReviewDecisionCommandService recordReviewDecisionCommandService;
  @Mock private SprintReviewQueryService sprintReviewQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    SprintReviewCommandController controller =
        new SprintReviewCommandController(
            startSprintReviewCommandService,
            prepareSprintReviewCommandService,
            registerReviewParticipantsCommandService,
            setReviewAgendaCommandService,
            recordReviewFeedbackCommandService,
            classifyReviewFeedbackCommandService,
            decideReviewFeedbackDispositionCommandService,
            updateExistingStoriesCommandService,
            createBacklogCandidateCommandService,
            recordReviewDecisionCommandService,
            demonstrateIncrementCommandService,
            endSprintReviewCommandService,
            sprintReviewQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintReviewExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/sprint-review")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("開始したとき、200で準備中のSprint Reviewを返す（IDは文字列）")
  void shouldStartSprintReview() throws Exception {
    SnowflakeId reviewId = SnowflakeId.of(7001L);
    SprintReview review =
        SprintReview.start(
            reviewId,
            SnowflakeId.of(1001L),
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    when(startSprintReviewCommandService.execute(any())).thenReturn(reviewId);
    when(sprintReviewQueryService.findById(reviewId)).thenReturn(Optional.of(review));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"7001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"status\":\"PREPARING\"")
        .contains("\"reviewDate\":\"2026-12-10\"");
    ArgumentCaptor<StartSprintReviewCommand> captor =
        ArgumentCaptor.forClass(StartSprintReviewCommand.class);
    verify(startSprintReviewCommandService).execute(captor.capture());
    assertThat(captor.getValue().sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(captor.getValue().actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
  }

  @Test
  @DisplayName("操作者IDが無いとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenActorMissing() throws Exception {
    MvcResult result = post("1001", "{}");

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString()).contains("actorEmployeeId");
    verifyNoInteractions(startSprintReviewCommandService);
  }

  @Test
  @DisplayName("操作者IDが空白のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenActorBlank() throws Exception {
    MvcResult result = post("1001", "{\"actorEmployeeId\":\" \"}");

    assertProblem(result, 400);
    verifyNoInteractions(startSprintReviewCommandService);
  }

  @Test
  @DisplayName("操作者IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenActorNotNumeric() throws Exception {
    MvcResult result = post("1001", "{\"actorEmployeeId\":\"abc\"}");

    assertProblem(result, 400);
    verifyNoInteractions(startSprintReviewCommandService);
  }

  @Test
  @DisplayName("Sprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    MvcResult result = post("abc", VALID_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(startSprintReviewCommandService);
  }

  @Test
  @DisplayName("対象Sprintが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenSprintMissing() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("操作者がPO/SMでないとき、403のProblem Detailsを返す（UC-SR-001 制約3）")
  void shouldReturnForbiddenWhenNotPoOrSm() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only PO or SM can start"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("Sprintが終了していない・開始済みのとき、409のProblem Detailsを返す（UC-SR-001 制約1・2）")
  void shouldReturnConflictOnIllegalState() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Sprint Review is already started for sprint: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 409);
  }

  @Test
  @DisplayName("同時の開始でDBの一意制約に違反したとき、409のProblem Detailsを返す（UC-SR-001 制約2）")
  void shouldReturnConflictOnUniqueViolation() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new DataIntegrityViolationException("uk_sprint_reviews_sprint"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 409);
  }

  // ---- UC-SR-002 Sprint Reviewを準備する ----

  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);

  private static String prepareBody(String incrementName) {
    return """
        {"actorEmployeeId":"8001",
         "summary":"検索機能を完成させた",
         "demoTargets":[{"incrementName":"%s","description":"全文検索のデモ","sprintBacklogItemId":"3001"}],
         "incompleteItems":[{"sprintBacklogItemId":"3002","reason":"外部APIの仕様確定待ち"}],
         "proceedWithoutDemo":false}
        """
        .formatted(incrementName);
  }

  private static final String VALID_PREPARE_BODY = prepareBody("検索機能");

  private MvcResult postPreparation(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/" + sprintId + "/sprint-review/preparation")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static SprintReview preparedReview() {
    SprintReview review =
        SprintReview.start(
            REVIEW_ID,
            SnowflakeId.of(1001L),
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
    return review;
  }

  private void givenPrepared() {
    when(prepareSprintReviewCommandService.execute(any())).thenReturn(REVIEW_ID);
    when(sprintReviewQueryService.findById(REVIEW_ID)).thenReturn(Optional.of(preparedReview()));
  }

  @Test
  @DisplayName("準備したとき、200で準備完了のSprint Reviewと準備内容を返す（IDは文字列）")
  void shouldPrepareSprintReview() throws Exception {
    givenPrepared();

    MvcResult result = postPreparation("1001", VALID_PREPARE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo("7001");
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("PREPARED");
    assertThat(JsonPath.<String>read(json, "$.summary")).isEqualTo("検索機能を完成させた");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].incrementName")).isEqualTo("検索機能");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].description"))
        .isEqualTo("全文検索のデモ");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].sprintBacklogItemId"))
        .isEqualTo("3001");
    assertThat(JsonPath.<String>read(json, "$.incompleteItems[0].sprintBacklogItemId"))
        .isEqualTo("3002");
    assertThat(JsonPath.<String>read(json, "$.incompleteItems[0].reason"))
        .isEqualTo("外部APIの仕様確定待ち");
  }

  @Test
  @DisplayName("準備したとき、パスのSprint IDと本文の内容をコマンドに渡す")
  void shouldPassPreparationToCommand() throws Exception {
    givenPrepared();

    postPreparation("1001", VALID_PREPARE_BODY);

    ArgumentCaptor<PrepareSprintReviewCommand> captor =
        ArgumentCaptor.forClass(PrepareSprintReviewCommand.class);
    verify(prepareSprintReviewCommandService).execute(captor.capture());
    PrepareSprintReviewCommand command = captor.getValue();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.summary()).isEqualTo("検索機能を完成させた");
    assertThat(command.demoTargets())
        .containsExactly(
            new PrepareSprintReviewCommand.DemoTarget(
                "検索機能", "全文検索のデモ", SnowflakeId.of(3001L)));
    assertThat(command.incompleteItems())
        .containsExactly(
            new PrepareSprintReviewCommand.IncompleteItem(
                SnowflakeId.of(3002L), "外部APIの仕様確定待ち"));
    assertThat(command.proceedWithoutDemo()).isFalse();
  }

  @Test
  @DisplayName("デモ対象なしの確認（proceedWithoutDemo=true）をコマンドに渡す（代替フロー5a）")
  void shouldPassProceedWithoutDemo() throws Exception {
    givenPrepared();

    postPreparation(
        "1001",
        """
        {"actorEmployeeId":"8001","demoTargets":[],
         "incompleteItems":[{"sprintBacklogItemId":"3002","reason":"外部APIの仕様確定待ち"}],
         "proceedWithoutDemo":true}
        """);

    ArgumentCaptor<PrepareSprintReviewCommand> captor =
        ArgumentCaptor.forClass(PrepareSprintReviewCommand.class);
    verify(prepareSprintReviewCommandService).execute(captor.capture());
    assertThat(captor.getValue().proceedWithoutDemo()).isTrue();
    assertThat(captor.getValue().demoTargets()).isEmpty();
    assertThat(captor.getValue().summary()).isNull();
  }

  @Test
  @DisplayName("デモ対象なしの確認を省略したとき、確認していないもの（false）としてコマンドに渡す")
  void shouldTreatMissingProceedWithoutDemoAsNotConfirmed() throws Exception {
    givenPrepared();

    postPreparation(
        "1001",
        """
        {"actorEmployeeId":"8001","demoTargets":[],"incompleteItems":[]}
        """);

    ArgumentCaptor<PrepareSprintReviewCommand> captor =
        ArgumentCaptor.forClass(PrepareSprintReviewCommand.class);
    verify(prepareSprintReviewCommandService).execute(captor.capture());
    assertThat(captor.getValue().proceedWithoutDemo()).isFalse();
  }

  @Test
  @DisplayName("準備の操作者IDが無いとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectPreparationWithoutActor() throws Exception {
    MvcResult result =
        postPreparation("1001", "{\"demoTargets\":[],\"incompleteItems\":[]}");

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString()).contains("actorEmployeeId");
    verifyNoInteractions(prepareSprintReviewCommandService);
  }

  /** 準備リクエストの必須項目を 1 つだけ欠いた本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> preparationBodiesMissingRequiredField() {
    return Stream.of(
        Arguments.of(
            "demoTargetsを省略",
            """
            {"actorEmployeeId":"8001",
             "incompleteItems":[{"sprintBacklogItemId":"3002","reason":"外部APIの仕様確定待ち"}]}
            """),
        Arguments.of(
            "incompleteItemsを省略",
            """
            {"actorEmployeeId":"8001",
             "demoTargets":[{"incrementName":"検索機能","sprintBacklogItemId":"3001"}]}
            """),
        Arguments.of(
            "未完了項目のreasonを省略",
            """
            {"actorEmployeeId":"8001",
             "demoTargets":[{"incrementName":"検索機能","sprintBacklogItemId":"3001"}],
             "incompleteItems":[{"sprintBacklogItemId":"3002"}]}
            """),
        Arguments.of(
            "デモ対象のsprintBacklogItemIdを省略",
            """
            {"actorEmployeeId":"8001",
             "demoTargets":[{"incrementName":"検索機能"}],
             "incompleteItems":[{"sprintBacklogItemId":"3002","reason":"外部APIの仕様確定待ち"}]}
            """),
        Arguments.of(
            "未完了項目のsprintBacklogItemIdを省略",
            """
            {"actorEmployeeId":"8001",
             "demoTargets":[{"incrementName":"検索機能","sprintBacklogItemId":"3001"}],
             "incompleteItems":[{"reason":"外部APIの仕様確定待ち"}]}
            """),
        Arguments.of(
            "デモ対象の要素がnull",
            """
            {"actorEmployeeId":"8001",
             "demoTargets":[null],
             "incompleteItems":[{"sprintBacklogItemId":"3002","reason":"外部APIの仕様確定待ち"}]}
            """));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("preparationBodiesMissingRequiredField")
  @DisplayName("準備リクエストの必須項目が欠けているとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectPreparationMissingRequiredField(String caseName, String body) throws Exception {
    MvcResult result = postPreparation("1001", body);

    assertProblem(result, 400);
    verifyNoInteractions(prepareSprintReviewCommandService);
  }

  @Test
  @DisplayName("準備のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectPreparationWithNonNumericSprintId() throws Exception {
    MvcResult result = postPreparation("abc", VALID_PREPARE_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(prepareSprintReviewCommandService);
  }

  @Test
  @DisplayName("デモ対象のSprint Backlog項目IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectNonNumericDemoTargetItemId() throws Exception {
    MvcResult result =
        postPreparation("1001", VALID_PREPARE_BODY.replace("\"3001\"", "\"abc\""));

    assertProblem(result, 400);
    verifyNoInteractions(prepareSprintReviewCommandService);
  }

  @Test
  @DisplayName("未完了項目のSprint Backlog項目IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectNonNumericIncompleteItemId() throws Exception {
    MvcResult result =
        postPreparation("1001", VALID_PREPARE_BODY.replace("\"3002\"", "\"abc\""));

    assertProblem(result, 400);
    verifyNoInteractions(prepareSprintReviewCommandService);
  }

  @Test
  @DisplayName("インクリメント名が空白のとき、400のProblem Detailsとなりコマンドは実行されない（INF-SR-04 必須）")
  void shouldRejectBlankIncrementName() throws Exception {
    MvcResult result = postPreparation("1001", prepareBody(" "));

    assertProblem(result, 400);
    verifyNoInteractions(prepareSprintReviewCommandService);
  }

  @Test
  @DisplayName("インクリメント名が最大文字数を超えるとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectTooLongIncrementName() throws Exception {
    MvcResult result =
        postPreparation(
            "1001", prepareBody("a".repeat(SprintReviewDemoTarget.INCREMENT_NAME_MAX_LENGTH + 1)));

    assertProblem(result, 400);
    verifyNoInteractions(prepareSprintReviewCommandService);
  }

  @Test
  @DisplayName("インクリメント名が最大文字数ちょうどのとき、受け付けてコマンドを実行する")
  void shouldAcceptIncrementNameAtMaxLength() throws Exception {
    givenPrepared();

    MvcResult result =
        postPreparation(
            "1001", prepareBody("a".repeat(SprintReviewDemoTarget.INCREMENT_NAME_MAX_LENGTH)));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    verify(prepareSprintReviewCommandService).execute(any());
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、準備は404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenPreparingUnstartedReview() throws Exception {
    when(prepareSprintReviewCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Review not found for sprint: 1001"));

    MvcResult result = postPreparation("1001", VALID_PREPARE_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPO・SM・開発者でないとき、準備は403のProblem Detailsを返す（SR-02 制約1）")
  void shouldReturnForbiddenWhenPreparingByOutsider() throws Exception {
    when(prepareSprintReviewCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("not a team member"));

    MvcResult result = postPreparation("1001", VALID_PREPARE_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("準備中でないSprint Reviewを準備したとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenNotPreparing() throws Exception {
    when(prepareSprintReviewCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Sprint Review is not preparing"));

    MvcResult result = postPreparation("1001", VALID_PREPARE_BODY);

    assertProblem(result, 409);
  }

  @Test
  @DisplayName("準備内容がSprint Backlogと一致しないとき、400のProblem Detailsで理由を返す")
  void shouldReturnBadRequestWhenReconciliationFails() throws Exception {
    when(prepareSprintReviewCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("No demo target is specified"));

    MvcResult result = postPreparation("1001", VALID_PREPARE_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("No demo target is specified");
  }

  @Test
  @DisplayName("同時の準備でversionが競合したとき、409のProblem Detailsを返す（楽観ロック）")
  void shouldReturnConflictOnOptimisticLockFailure() throws Exception {
    when(prepareSprintReviewCommandService.execute(any()))
        .thenThrow(new ObjectOptimisticLockingFailureException(SprintReview.class, REVIEW_ID));

    MvcResult result = postPreparation("1001", VALID_PREPARE_BODY);

    assertProblem(result, 409);
  }

  // ---- UC-SR-004 Review議題を設定する ----

  private static String agendaBody(String goalTitle, String goalType) {
    return """
        {"actorEmployeeId":"8001",
         "agendaItems":[
           {"agendaType":"%s","title":"%s","description":"ゴールの達成度"},
           {"agendaType":"INCREMENT_DEMO","title":"成果デモ"},
           {"agendaType":"OTHER","title":"フィードバック","description":"意見交換"}]}
        """
        .formatted(goalType, goalTitle);
  }

  private static final String VALID_AGENDA_BODY =
      agendaBody("Sprint Goalの確認", "SPRINT_GOAL_CHECK");

  private MvcResult putAgenda(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/sprints/" + sprintId + "/sprint-review/agenda")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static SprintReview reviewWithAgenda() {
    LocalDateTime setAt = LocalDateTime.of(2026, 12, 11, 15, 0);
    SprintReview review =
        SprintReview.start(
            REVIEW_ID,
            SnowflakeId.of(1001L),
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    review.setAgenda(
        List.of(
            ReviewAgenda.create(
                SnowflakeId.of(9001L),
                ReviewAgendaType.SPRINT_GOAL_CHECK,
                "Sprint Goalの確認",
                1,
                "ゴールの達成度",
                setAt),
            ReviewAgenda.create(
                SnowflakeId.of(9002L), ReviewAgendaType.INCREMENT_DEMO, "成果デモ", 2, null, setAt),
            ReviewAgenda.create(
                SnowflakeId.of(9003L), ReviewAgendaType.OTHER, "フィードバック", 3, "意見交換", setAt)),
        setAt);
    return review;
  }

  private void givenAgendaSet() {
    when(setReviewAgendaCommandService.execute(any())).thenReturn(REVIEW_ID);
    when(sprintReviewQueryService.findById(REVIEW_ID)).thenReturn(Optional.of(reviewWithAgenda()));
  }

  @Test
  @DisplayName("議題を設定したとき、200でSprint Reviewと順序付きの議題を返す（IDは文字列、区分はコード値）")
  void shouldSetReviewAgenda() throws Exception {
    givenAgendaSet();

    MvcResult result = putAgenda("1001", VALID_AGENDA_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo("7001");
    assertThat(JsonPath.<List<String>>read(json, "$.agendaItems[*].id"))
        .containsExactly("9001", "9002", "9003");
    assertThat(JsonPath.<List<String>>read(json, "$.agendaItems[*].agendaType"))
        .containsExactly("SPRINT_GOAL_CHECK", "INCREMENT_DEMO", "OTHER");
    assertThat(JsonPath.<List<String>>read(json, "$.agendaItems[*].title"))
        .containsExactly("Sprint Goalの確認", "成果デモ", "フィードバック");
    assertThat(JsonPath.<List<Integer>>read(json, "$.agendaItems[*].displayOrder"))
        .containsExactly(1, 2, 3);
    assertThat(JsonPath.<String>read(json, "$.agendaItems[0].description")).isEqualTo("ゴールの達成度");
  }

  @Test
  @DisplayName("議題を設定したとき、パスのSprint ID・操作者・一覧の並び順どおりの議題をコマンドに渡す（説明の省略はnull）")
  void shouldPassAgendaToCommandInRequestOrder() throws Exception {
    givenAgendaSet();

    putAgenda("1001", VALID_AGENDA_BODY);

    ArgumentCaptor<SetReviewAgendaCommand> captor =
        ArgumentCaptor.forClass(SetReviewAgendaCommand.class);
    verify(setReviewAgendaCommandService).execute(captor.capture());
    SetReviewAgendaCommand command = captor.getValue();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.agendaItems())
        .containsExactly(
            new SetReviewAgendaCommand.AgendaItem(
                ReviewAgendaType.SPRINT_GOAL_CHECK, "Sprint Goalの確認", "ゴールの達成度"),
            new SetReviewAgendaCommand.AgendaItem(ReviewAgendaType.INCREMENT_DEMO, "成果デモ", null),
            new SetReviewAgendaCommand.AgendaItem(ReviewAgendaType.OTHER, "フィードバック", "意見交換"));
  }

  /** 議題設定リクエストの必須項目を 1 つだけ欠いた、または不正にした本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> invalidAgendaBodies() {
    return Stream.of(
        Arguments.of(
            "actorEmployeeIdを省略",
            """
            {"agendaItems":[{"agendaType":"SPRINT_GOAL_CHECK","title":"Sprint Goalの確認"},
                            {"agendaType":"INCREMENT_DEMO","title":"成果デモ"}]}
            """),
        Arguments.of("agendaItemsを省略", "{\"actorEmployeeId\":\"8001\"}"),
        Arguments.of(
            "議題の要素がnull",
            """
            {"actorEmployeeId":"8001","agendaItems":[null]}
            """),
        Arguments.of(
            "議題名を省略",
            """
            {"actorEmployeeId":"8001",
             "agendaItems":[{"agendaType":"SPRINT_GOAL_CHECK"},
                            {"agendaType":"INCREMENT_DEMO","title":"成果デモ"}]}
            """),
        Arguments.of("議題名が空白", agendaBody(" ", "SPRINT_GOAL_CHECK")),
        Arguments.of(
            "区分を省略",
            """
            {"actorEmployeeId":"8001",
             "agendaItems":[{"title":"Sprint Goalの確認"},
                            {"agendaType":"INCREMENT_DEMO","title":"成果デモ"}]}
            """),
        Arguments.of("区分が定義にないコード値", agendaBody("Sprint Goalの確認", "UNKNOWN")),
        Arguments.of("区分に表示ラベルを指定（ADR-003 コード値で受け取る）", agendaBody("Sprint Goalの確認", "成果デモ")),
        Arguments.of("操作者IDが数値でない", VALID_AGENDA_BODY.replace("\"8001\"", "\"abc\"")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidAgendaBodies")
  @DisplayName("議題設定リクエストが不正なとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectInvalidAgendaRequest(String caseName, String body) throws Exception {
    MvcResult result = putAgenda("1001", body);

    assertProblem(result, 400);
    verifyNoInteractions(setReviewAgendaCommandService);
  }

  @Test
  @DisplayName("議題設定のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectAgendaWithNonNumericSprintId() throws Exception {
    MvcResult result = putAgenda("abc", VALID_AGENDA_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(setReviewAgendaCommandService);
  }

  @Test
  @DisplayName("議題名が最大文字数を超えるとき、400のProblem Detailsとなりコマンドは実行されない（INF-SR-03 議題名）")
  void shouldRejectTooLongAgendaTitle() throws Exception {
    MvcResult result =
        putAgenda(
            "1001",
            agendaBody("a".repeat(ReviewAgenda.TITLE_MAX_LENGTH + 1), "SPRINT_GOAL_CHECK"));

    assertProblem(result, 400);
    verifyNoInteractions(setReviewAgendaCommandService);
  }

  @Test
  @DisplayName("議題名が最大文字数ちょうどのとき、受け付けてコマンドを実行する")
  void shouldAcceptAgendaTitleAtMaxLength() throws Exception {
    givenAgendaSet();

    MvcResult result =
        putAgenda("1001", agendaBody("a".repeat(ReviewAgenda.TITLE_MAX_LENGTH), "SPRINT_GOAL_CHECK"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    verify(setReviewAgendaCommandService).execute(any());
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、議題設定は404のProblem Detailsを返す（前置条件）")
  void shouldReturnNotFoundWhenSettingAgendaOfUnstartedReview() throws Exception {
    when(setReviewAgendaCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Review not found for sprint: 1001"));

    MvcResult result = putAgenda("1001", VALID_AGENDA_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPO/SMでないとき、議題設定は403のProblem Detailsを返す（関連アクター ACT-02・ACT-03）")
  void shouldReturnForbiddenWhenSettingAgendaByNonPoOrSm() throws Exception {
    when(setReviewAgendaCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only PO or SM can set agenda"));

    MvcResult result = putAgenda("1001", VALID_AGENDA_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("議題を設定できない状態のとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenAgendaNotSettable() throws Exception {
    when(setReviewAgendaCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Agenda can not be set"));

    MvcResult result = putAgenda("1001", VALID_AGENDA_BODY);

    assertProblem(result, 409);
  }

  @Test
  @DisplayName("必須議題がないなど入力の照合に失敗したとき、400のProblem Detailsで理由を返す（制約1）")
  void shouldReturnBadRequestWhenRequiredAgendaMissing() throws Exception {
    when(setReviewAgendaCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Required agenda is missing: INCREMENT_DEMO"));

    MvcResult result = putAgenda("1001", VALID_AGENDA_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Required agenda is missing: INCREMENT_DEMO");
  }

  // ---- UC-SR-003 Review参加者を登録する ----

  private static final LocalDateTime REGISTERED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);

  /** 既存の従業員（PO）を選択した参加者と、新規に入力したステークホルダーを登録する本文。 */
  private static String participantsBody(String stakeholderName) {
    return """
        {"actorEmployeeId":"8001",
         "participants":[
           {"employeeId":"8001","name":"山田 PO","role":"PRODUCT_OWNER"},
           {"name":"%s","role":"STAKEHOLDER"}]}
        """
        .formatted(stakeholderName);
  }

  private static final String VALID_PARTICIPANTS_BODY = participantsBody("顧客 花子");

  private MvcResult postParticipants(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/" + sprintId + "/sprint-review/participants")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static SprintReview reviewWithParticipants() {
    SprintReview review =
        SprintReview.start(
            REVIEW_ID,
            SnowflakeId.of(1001L),
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L),
                SnowflakeId.of(8001L),
                "山田 PO",
                ReviewParticipantRole.PRODUCT_OWNER,
                REGISTERED_AT),
            ReviewParticipant.create(
                SnowflakeId.of(9102L),
                null,
                "顧客 花子",
                ReviewParticipantRole.STAKEHOLDER,
                REGISTERED_AT)),
        REGISTERED_AT);
    return review;
  }

  private void givenRegistered() {
    when(registerReviewParticipantsCommandService.execute(any())).thenReturn(REVIEW_ID);
    when(sprintReviewQueryService.findById(REVIEW_ID))
        .thenReturn(Optional.of(reviewWithParticipants()));
  }

  @Test
  @DisplayName("参加者を登録したとき、200で登録済みの参加者を含むSprint Reviewを返す（IDと従業員IDは文字列、基本フロー6）")
  void shouldRegisterParticipants() throws Exception {
    givenRegistered();

    MvcResult result = postParticipants("1001", VALID_PARTICIPANTS_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo("7001");
    assertThat(JsonPath.<String>read(json, "$.participants[0].id")).isEqualTo("9101");
    assertThat(JsonPath.<String>read(json, "$.participants[0].employeeId")).isEqualTo("8001");
    assertThat(JsonPath.<String>read(json, "$.participants[0].name")).isEqualTo("山田 PO");
    assertThat(JsonPath.<String>read(json, "$.participants[0].role")).isEqualTo("PRODUCT_OWNER");
    assertThat(JsonPath.<String>read(json, "$.participants[1].id")).isEqualTo("9102");
    assertThat(JsonPath.<Object>read(json, "$.participants[1].employeeId")).isNull();
    assertThat(JsonPath.<String>read(json, "$.participants[1].role")).isEqualTo("STAKEHOLDER");
  }

  @Test
  @DisplayName("参加者を登録したとき、パスのSprint IDと本文の参加者（従業員IDの有無・名前・役割）をコマンドに渡す（代替フロー2a・2b）")
  void shouldPassParticipantsToCommand() throws Exception {
    givenRegistered();

    postParticipants("1001", VALID_PARTICIPANTS_BODY);

    ArgumentCaptor<RegisterReviewParticipantsCommand> captor =
        ArgumentCaptor.forClass(RegisterReviewParticipantsCommand.class);
    verify(registerReviewParticipantsCommandService).execute(captor.capture());
    RegisterReviewParticipantsCommand command = captor.getValue();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.participants())
        .containsExactly(
            new RegisterReviewParticipantsCommand.Participant(
                SnowflakeId.of(8001L), "山田 PO", ReviewParticipantRole.PRODUCT_OWNER),
            new RegisterReviewParticipantsCommand.Participant(
                null, "顧客 花子", ReviewParticipantRole.STAKEHOLDER));
  }

  @Test
  @DisplayName("参加者登録の操作者IDが無いとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectParticipantsWithoutActor() throws Exception {
    MvcResult result =
        postParticipants(
            "1001", "{\"participants\":[{\"name\":\"顧客 花子\",\"role\":\"STAKEHOLDER\"}]}");

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString()).contains("actorEmployeeId");
    verifyNoInteractions(registerReviewParticipantsCommandService);
  }

  /** 参加者登録リクエストの必須項目を欠く、または不正な値を持つ本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> invalidParticipantsBodies() {
    return Stream.of(
        Arguments.of("participantsを省略", "{\"actorEmployeeId\":\"8001\"}"),
        Arguments.of("participantsが空", "{\"actorEmployeeId\":\"8001\",\"participants\":[]}"),
        Arguments.of(
            "参加者の要素がnull", "{\"actorEmployeeId\":\"8001\",\"participants\":[null]}"),
        Arguments.of(
            "参加者名を省略",
            "{\"actorEmployeeId\":\"8001\",\"participants\":[{\"role\":\"STAKEHOLDER\"}]}"),
        Arguments.of("参加者名が空白", participantsBody(" ")),
        Arguments.of(
            "役割を省略",
            "{\"actorEmployeeId\":\"8001\",\"participants\":[{\"name\":\"顧客 花子\"}]}"),
        Arguments.of(
            "役割が定義にないコード値",
            "{\"actorEmployeeId\":\"8001\",\"participants\":"
                + "[{\"name\":\"顧客 花子\",\"role\":\"GUEST\"}]}"),
        Arguments.of(
            "役割が表示ラベル",
            "{\"actorEmployeeId\":\"8001\",\"participants\":"
                + "[{\"name\":\"顧客 花子\",\"role\":\"ステークホルダー\"}]}"),
        Arguments.of(
            "従業員IDが数値でない",
            "{\"actorEmployeeId\":\"8001\",\"participants\":"
                + "[{\"employeeId\":\"abc\",\"name\":\"山田 PO\",\"role\":\"PRODUCT_OWNER\"}]}"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidParticipantsBodies")
  @DisplayName("参加者登録リクエストの必須項目が欠けている・値が不正なとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectInvalidParticipantsBody(String caseName, String body) throws Exception {
    MvcResult result = postParticipants("1001", body);

    assertProblem(result, 400);
    verifyNoInteractions(registerReviewParticipantsCommandService);
  }

  @Test
  @DisplayName("参加者登録のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectParticipantsWithNonNumericSprintId() throws Exception {
    MvcResult result = postParticipants("abc", VALID_PARTICIPANTS_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(registerReviewParticipantsCommandService);
  }

  @Test
  @DisplayName("参加者名が最大文字数を超えるとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectTooLongParticipantName() throws Exception {
    MvcResult result =
        postParticipants(
            "1001", participantsBody("a".repeat(ReviewParticipant.NAME_MAX_LENGTH + 1)));

    assertProblem(result, 400);
    verifyNoInteractions(registerReviewParticipantsCommandService);
  }

  @Test
  @DisplayName("参加者名が最大文字数ちょうどのとき、受け付けてコマンドを実行する")
  void shouldAcceptParticipantNameAtMaxLength() throws Exception {
    givenRegistered();

    MvcResult result =
        postParticipants("1001", participantsBody("a".repeat(ReviewParticipant.NAME_MAX_LENGTH)));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    verify(registerReviewParticipantsCommandService).execute(any());
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、参加者登録は404のProblem Detailsを返す（前置条件）")
  void shouldReturnNotFoundWhenRegisteringToUnstartedReview() throws Exception {
    when(registerReviewParticipantsCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Review not found for sprint: 1001"));

    MvcResult result = postParticipants("1001", VALID_PARTICIPANTS_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPO・SMでないとき、参加者登録は403のProblem Detailsを返す")
  void shouldReturnForbiddenWhenRegisteringByNonPoSm() throws Exception {
    when(registerReviewParticipantsCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only PO or SM can register"));

    MvcResult result = postParticipants("1001", VALID_PARTICIPANTS_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("参加者を登録できない状態のSprint Reviewのとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenNotRegistrable() throws Exception {
    when(registerReviewParticipantsCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Sprint Review is in progress"));

    MvcResult result = postParticipants("1001", VALID_PARTICIPANTS_BODY);

    assertProblem(result, 409);
  }

  @Test
  @DisplayName("Scrum Teamが欠けている・役割が誤っているとき、400のProblem Detailsで理由を返す（制約1・2）")
  void shouldReturnBadRequestWhenConstraintViolated() throws Exception {
    when(registerReviewParticipantsCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Scrum Team member is missing: [8003]"));

    MvcResult result = postParticipants("1001", VALID_PARTICIPANTS_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Scrum Team member is missing: [8003]");
  }

  @Test
  @DisplayName("同時の参加者登録でversionが競合したとき、409のProblem Detailsを返す（楽観ロック）")
  void shouldReturnConflictOnOptimisticLockFailureWhenRegistering() throws Exception {
    when(registerReviewParticipantsCommandService.execute(any()))
        .thenThrow(new ObjectOptimisticLockingFailureException(SprintReview.class, REVIEW_ID));

    MvcResult result = postParticipants("1001", VALID_PARTICIPANTS_BODY);

    assertProblem(result, 409);
  }

  // ---- UC-SR-006 インクリメントをデモする ----

  private static final LocalDateTime DEMONSTRATED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);

  private static final String VALID_DEMONSTRATION_BODY =
      """
      {"actorEmployeeId":"8003",
       "description":"キーワード検索を実演",
       "outcome":"SUCCEEDED",
       "result":"検索結果が1秒以内に表示された"}
      """;

  private MvcResult postDemonstration(String sprintId, String demoTargetId, String body)
      throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/"
                        + sprintId
                        + "/sprint-review/demo-targets/"
                        + demoTargetId
                        + "/demonstration")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  /** 準備したデモ対象（9001）に失敗のデモを記録した、開催中の Sprint Review。 */
  private static SprintReview demonstratedReview() {
    SprintReview review = preparedReview();
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
    review.demonstrate(
        SnowflakeId.of(9001L),
        null,
        DemoOutcome.FAILED,
        "検索結果が表示されなかった",
        "検索インデックスが未作成だった",
        DEMONSTRATED_AT);
    return review;
  }

  private void givenDemonstrated() {
    when(demonstrateIncrementCommandService.execute(any())).thenReturn(REVIEW_ID);
    when(sprintReviewQueryService.findById(REVIEW_ID))
        .thenReturn(Optional.of(demonstratedReview()));
  }

  @Test
  @DisplayName("デモを記録したとき、200でデモ対象の成否（コード値）・実施結果・失敗の理由・実施日時を含むSprint Reviewを返す（基本フロー7）")
  void shouldReturnDemonstratedReview() throws Exception {
    givenDemonstrated();

    MvcResult result = postDemonstration("1001", "9001", VALID_DEMONSTRATION_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo("7001");
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("IN_PROGRESS");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].id")).isEqualTo("9001");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].outcome")).isEqualTo("FAILED");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].result"))
        .isEqualTo("検索結果が表示されなかった");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].failureReason"))
        .isEqualTo("検索インデックスが未作成だった");
    assertThat(JsonPath.<String>read(json, "$.demoTargets[0].demonstratedAt"))
        .startsWith("2026-12-12T10:00");
  }

  @Test
  @DisplayName("デモを記録したとき、パスのSprint ID・デモ対象IDと本文の操作者・説明・成否・実施結果をコマンドに渡す（失敗の理由の省略はnull）")
  void shouldPassDemonstrationToCommand() throws Exception {
    givenDemonstrated();

    postDemonstration("1001", "9001", VALID_DEMONSTRATION_BODY);

    ArgumentCaptor<DemonstrateIncrementCommand> captor =
        ArgumentCaptor.forClass(DemonstrateIncrementCommand.class);
    verify(demonstrateIncrementCommandService).execute(captor.capture());
    DemonstrateIncrementCommand command = captor.getValue();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.demoTargetId()).isEqualTo(SnowflakeId.of(9001L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8003L));
    assertThat(command.description()).isEqualTo("キーワード検索を実演");
    assertThat(command.outcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(command.result()).isEqualTo("検索結果が1秒以内に表示された");
    assertThat(command.failureReason()).isNull();
  }

  @Test
  @DisplayName("失敗のデモを記録したとき、成否FAILEDと失敗の理由をコマンドに渡す（代替フロー4a、説明・実施結果の省略はnull）")
  void shouldPassFailedDemonstrationToCommand() throws Exception {
    givenDemonstrated();

    postDemonstration(
        "1001",
        "9001",
        """
        {"actorEmployeeId":"8003","outcome":"FAILED","failureReason":"検索インデックスが未作成だった"}
        """);

    ArgumentCaptor<DemonstrateIncrementCommand> captor =
        ArgumentCaptor.forClass(DemonstrateIncrementCommand.class);
    verify(demonstrateIncrementCommandService).execute(captor.capture());
    DemonstrateIncrementCommand command = captor.getValue();
    assertThat(command.outcome()).isEqualTo(DemoOutcome.FAILED);
    assertThat(command.failureReason()).isEqualTo("検索インデックスが未作成だった");
    assertThat(command.description()).isNull();
    assertThat(command.result()).isNull();
  }

  static Stream<Arguments> invalidDemonstrationBodies() {
    return Stream.of(
        Arguments.of("操作者IDを省略", "{\"outcome\":\"SUCCEEDED\"}"),
        Arguments.of("操作者IDが空白", "{\"actorEmployeeId\":\" \",\"outcome\":\"SUCCEEDED\"}"),
        Arguments.of("操作者IDが数値でない", "{\"actorEmployeeId\":\"abc\",\"outcome\":\"SUCCEEDED\"}"),
        Arguments.of("成否を省略", "{\"actorEmployeeId\":\"8003\"}"),
        Arguments.of("成否が空白", "{\"actorEmployeeId\":\"8003\",\"outcome\":\" \"}"),
        Arguments.of("成否が定義にないコード値", "{\"actorEmployeeId\":\"8003\",\"outcome\":\"UNKNOWN\"}"),
        Arguments.of(
            "成否に表示ラベルを指定（ADR-003 コード値で受け取る）",
            "{\"actorEmployeeId\":\"8003\",\"outcome\":\"成功\"}"),
        Arguments.of(
            "成否のコード値が小文字（ADR-003 コード値で受け取る）",
            "{\"actorEmployeeId\":\"8003\",\"outcome\":\"succeeded\"}"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidDemonstrationBodies")
  @DisplayName("デモ記録リクエストが不正なとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectInvalidDemonstrationRequest(String caseName, String body) throws Exception {
    MvcResult result = postDemonstration("1001", "9001", body);

    assertProblem(result, 400);
    verifyNoInteractions(demonstrateIncrementCommandService);
  }

  @Test
  @DisplayName("デモ記録のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectDemonstrationWithNonNumericSprintId() throws Exception {
    MvcResult result = postDemonstration("abc", "9001", VALID_DEMONSTRATION_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(demonstrateIncrementCommandService);
  }

  @Test
  @DisplayName("デモ対象IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectDemonstrationWithNonNumericDemoTargetId() throws Exception {
    MvcResult result = postDemonstration("1001", "abc", VALID_DEMONSTRATION_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(demonstrateIncrementCommandService);
  }

  @Test
  @DisplayName("準備していないデモ対象・開始されていないSprint Reviewのとき、デモ記録は404のProblem Detailsを返す（前置条件）")
  void shouldReturnNotFoundWhenDemoTargetMissing() throws Exception {
    when(demonstrateIncrementCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Demo target not found: 9001"));

    MvcResult result = postDemonstration("1001", "9001", VALID_DEMONSTRATION_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者が開発者でないとき、デモ記録は403のProblem Detailsを返す（関連アクター ACT-04）")
  void shouldReturnForbiddenWhenDemonstratingByNonDeveloper() throws Exception {
    when(demonstrateIncrementCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only a developer can demonstrate"));

    MvcResult result = postDemonstration("1001", "9001", VALID_DEMONSTRATION_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("Sprint Reviewが開催中でないとき、デモ記録は409のProblem Detailsを返す（前置条件）")
  void shouldReturnConflictWhenNotInProgress() throws Exception {
    when(demonstrateIncrementCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Sprint Review is not in progress"));

    MvcResult result = postDemonstration("1001", "9001", VALID_DEMONSTRATION_BODY);

    assertProblem(result, 409);
  }

  @Test
  @DisplayName("DoDを満たしていない・失敗の理由がないなど照合に失敗したとき、デモ記録は400のProblem Detailsで理由を返す（制約1、代替フロー4a）")
  void shouldReturnBadRequestWhenDemonstrationRejected() throws Exception {
    when(demonstrateIncrementCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Demo target must be a done item: 3001"));

    MvcResult result = postDemonstration("1001", "9001", VALID_DEMONSTRATION_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Demo target must be a done item: 3001");
  }

  @Test
  @DisplayName("同時のデモ記録でversionが競合したとき、409のProblem Detailsを返す（楽観ロック）")
  void shouldReturnConflictOnOptimisticLockFailureWhenDemonstrating() throws Exception {
    when(demonstrateIncrementCommandService.execute(any()))
        .thenThrow(new ObjectOptimisticLockingFailureException(SprintReview.class, REVIEW_ID));

    MvcResult result = postDemonstration("1001", "9001", VALID_DEMONSTRATION_BODY);

    assertProblem(result, 409);
  }

  // ---- UC-SR-007 ステークホルダーフィードバックを記録する ----

  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 15);

  /** 必須項目（操作者・内容・発言者）と任意項目（補足・関連・添付）をすべて指定した本文。 */
  private static String feedbackBody(String speaker) {
    return """
        {"actorEmployeeId":"8001",
         "content":"検索結果の並び順を関連度順にしてほしい",
         "speaker":"%s",
         "supplement":"次のSprintで検討",
         "relatedItems":[
           {"type":"STORY","itemId":"3001"},
           {"type":"FEATURE","itemId":"3101"},
           {"type":"EPIC","itemId":"3201"}],
         "attachments":["https://example.com/slides.pdf","/shared/review/memo.txt"]}
        """
        .formatted(speaker);
  }

  private static final String VALID_FEEDBACK_BODY = feedbackBody("顧客 花子");

  /** 必須項目だけの本文（関連・添付・補足を省略、代替フロー4a・5a）。 */
  private static final String REQUIRED_ONLY_FEEDBACK_BODY =
      """
      {"actorEmployeeId":"8001","content":"検索結果の並び順を関連度順にしてほしい","speaker":"顧客 花子"}
      """;

  private MvcResult postFeedback(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/sprint-review/feedbacks")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static ReviewFeedback recordedFeedback() {
    return ReviewFeedback.record(
        FEEDBACK_ID,
        REVIEW_ID,
        "検索結果の並び順を関連度順にしてほしい",
        "顧客 花子",
        "次のSprintで検討",
        List.of(
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L)),
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.FEATURE, SnowflakeId.of(3101L)),
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.EPIC, SnowflakeId.of(3201L))),
        List.of("https://example.com/slides.pdf", "/shared/review/memo.txt"),
        SnowflakeId.of(8001L),
        RECORDED_AT);
  }

  private void givenFeedbackRecorded() {
    ReviewFeedback feedback = recordedFeedback();
    when(recordReviewFeedbackCommandService.execute(any())).thenReturn(FEEDBACK_ID);
    when(sprintReviewQueryService.findFeedbackById(FEEDBACK_ID)).thenReturn(Optional.of(feedback));
  }

  @Test
  @DisplayName("フィードバックを記録したとき、200で記録したフィードバックを返す（ID・関連IDは文字列、種別はコード値、基本フロー9）")
  void shouldRecordFeedback() throws Exception {
    givenFeedbackRecorded();

    MvcResult result = postFeedback("1001", VALID_FEEDBACK_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo("9501");
    assertThat(JsonPath.<String>read(json, "$.sprintReviewId")).isEqualTo("7001");
    assertThat(JsonPath.<String>read(json, "$.content"))
        .isEqualTo("検索結果の並び順を関連度順にしてほしい");
    assertThat(JsonPath.<String>read(json, "$.speaker")).isEqualTo("顧客 花子");
    assertThat(JsonPath.<String>read(json, "$.supplement")).isEqualTo("次のSprintで検討");
    assertThat(JsonPath.<List<String>>read(json, "$.relatedItems[*].type"))
        .containsExactly("STORY", "FEATURE", "EPIC");
    assertThat(JsonPath.<List<String>>read(json, "$.relatedItems[*].itemId"))
        .containsExactly("3001", "3101", "3201");
    assertThat(JsonPath.<List<String>>read(json, "$.attachments"))
        .containsExactly("https://example.com/slides.pdf", "/shared/review/memo.txt");
    assertThat(JsonPath.<String>read(json, "$.recordedBy")).isEqualTo("8001");
    assertThat(LocalDateTime.parse(JsonPath.<String>read(json, "$.recordedAt")))
        .isEqualTo(RECORDED_AT);
  }

  @Test
  @DisplayName("フィードバックを記録したとき、パスのSprint ID・操作者・内容・発言者・補足・関連（並び順どおり）・添付をコマンドに渡す")
  void shouldPassFeedbackToCommand() throws Exception {
    givenFeedbackRecorded();

    postFeedback("1001", VALID_FEEDBACK_BODY);

    ArgumentCaptor<RecordReviewFeedbackCommand> captor =
        ArgumentCaptor.forClass(RecordReviewFeedbackCommand.class);
    verify(recordReviewFeedbackCommandService).execute(captor.capture());
    RecordReviewFeedbackCommand command = captor.getValue();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.content()).isEqualTo("検索結果の並び順を関連度順にしてほしい");
    assertThat(command.speaker()).isEqualTo("顧客 花子");
    assertThat(command.supplement()).isEqualTo("次のSprintで検討");
    assertThat(command.relatedItems())
        .containsExactly(
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L)),
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.FEATURE, SnowflakeId.of(3101L)),
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.EPIC, SnowflakeId.of(3201L)));
    assertThat(command.attachments())
        .containsExactly("https://example.com/slides.pdf", "/shared/review/memo.txt");
  }

  @Test
  @DisplayName("関連・添付・補足を省略したとき、受け付けて関連と添付は空、補足はnullでコマンドに渡す（代替フロー4a・5a、制約1）")
  void shouldAcceptFeedbackWithRequiredFieldsOnly() throws Exception {
    givenFeedbackRecorded();

    MvcResult result = postFeedback("1001", REQUIRED_ONLY_FEEDBACK_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    ArgumentCaptor<RecordReviewFeedbackCommand> captor =
        ArgumentCaptor.forClass(RecordReviewFeedbackCommand.class);
    verify(recordReviewFeedbackCommandService).execute(captor.capture());
    assertThat(captor.getValue().relatedItems()).isEmpty();
    assertThat(captor.getValue().attachments()).isEmpty();
    assertThat(captor.getValue().supplement()).isNull();
  }

  /** フィードバック記録リクエストの必須項目を 1 つだけ欠いた、または不正にした本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> invalidFeedbackBodies() {
    return Stream.of(
        Arguments.of(
            "actorEmployeeIdを省略",
            "{\"content\":\"要望\",\"speaker\":\"顧客 花子\"}"),
        Arguments.of(
            "actorEmployeeIdが空白",
            "{\"actorEmployeeId\":\" \",\"content\":\"要望\",\"speaker\":\"顧客 花子\"}"),
        Arguments.of(
            "操作者IDが数値でない",
            VALID_FEEDBACK_BODY.replace("\"actorEmployeeId\":\"8001\"", "\"actorEmployeeId\":\"abc\"")),
        Arguments.of(
            "内容を省略", "{\"actorEmployeeId\":\"8001\",\"speaker\":\"顧客 花子\"}"),
        Arguments.of(
            "内容が空白",
            "{\"actorEmployeeId\":\"8001\",\"content\":\" \",\"speaker\":\"顧客 花子\"}"),
        Arguments.of("発言者を省略", "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\"}"),
        Arguments.of("発言者が空白", feedbackBody(" ")),
        Arguments.of(
            "関連の要素がnull",
            "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\",\"speaker\":\"顧客 花子\","
                + "\"relatedItems\":[null]}"),
        Arguments.of(
            "関連の種別を省略",
            "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\",\"speaker\":\"顧客 花子\","
                + "\"relatedItems\":[{\"itemId\":\"3001\"}]}"),
        Arguments.of(
            "関連の種別が定義にないコード値",
            "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\",\"speaker\":\"顧客 花子\","
                + "\"relatedItems\":[{\"type\":\"TASK\",\"itemId\":\"3001\"}]}"),
        Arguments.of(
            "関連の種別に表示ラベルを指定（ADR-003 コード値で受け取る）",
            "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\",\"speaker\":\"顧客 花子\","
                + "\"relatedItems\":[{\"type\":\""
                + ReviewFeedbackRelatedItemType.STORY.label()
                + "\",\"itemId\":\"3001\"}]}"),
        Arguments.of(
            "関連のIDを省略",
            "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\",\"speaker\":\"顧客 花子\","
                + "\"relatedItems\":[{\"type\":\"STORY\"}]}"),
        Arguments.of(
            "関連のIDが数値でない",
            "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\",\"speaker\":\"顧客 花子\","
                + "\"relatedItems\":[{\"type\":\"STORY\",\"itemId\":\"abc\"}]}"),
        Arguments.of(
            "添付資料の要素がnull",
            "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\",\"speaker\":\"顧客 花子\","
                + "\"attachments\":[null]}"),
        Arguments.of(
            "添付資料の要素が空白",
            "{\"actorEmployeeId\":\"8001\",\"content\":\"要望\",\"speaker\":\"顧客 花子\","
                + "\"attachments\":[\" \"]}"),
        Arguments.of(
            "発言者が最大文字数を超える",
            feedbackBody("a".repeat(ReviewFeedback.SPEAKER_MAX_LENGTH + 1))));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidFeedbackBodies")
  @DisplayName("フィードバック記録リクエストが不正なとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectInvalidFeedbackRequest(String caseName, String body) throws Exception {
    MvcResult result = postFeedback("1001", body);

    assertProblem(result, 400);
    verifyNoInteractions(recordReviewFeedbackCommandService);
  }

  @Test
  @DisplayName("フィードバック記録のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectFeedbackWithNonNumericSprintId() throws Exception {
    MvcResult result = postFeedback("abc", VALID_FEEDBACK_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(recordReviewFeedbackCommandService);
  }

  @Test
  @DisplayName("発言者が最大文字数ちょうどのとき、受け付けてコマンドを実行する")
  void shouldAcceptSpeakerAtMaxLength() throws Exception {
    givenFeedbackRecorded();

    MvcResult result =
        postFeedback("1001", feedbackBody("a".repeat(ReviewFeedback.SPEAKER_MAX_LENGTH)));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    verify(recordReviewFeedbackCommandService).execute(any());
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていない・Sprintが存在しないとき、フィードバック記録は404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenRecordingFeedbackOfUnstartedReview() throws Exception {
    when(recordReviewFeedbackCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Review not found for sprint: 1001"));

    MvcResult result = postFeedback("1001", VALID_FEEDBACK_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPO・SM・ステークホルダーでないとき、フィードバック記録は403のProblem Detailsを返す")
  void shouldReturnForbiddenWhenRecordingFeedbackByOutsider() throws Exception {
    when(recordReviewFeedbackCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Not allowed to record feedback"));

    MvcResult result = postFeedback("1001", VALID_FEEDBACK_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("Sprint Reviewが開催中でないとき、フィードバック記録は409のProblem Detailsを返す（前置条件「実施中」）")
  void shouldReturnConflictWhenReviewNotInProgress() throws Exception {
    when(recordReviewFeedbackCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Sprint Review is not in progress"));

    MvcResult result = postFeedback("1001", VALID_FEEDBACK_BODY);

    assertProblem(result, 409);
  }

  @Test
  @DisplayName("関連の重複など入力の照合に失敗したとき、400のProblem Detailsで理由を返す")
  void shouldReturnBadRequestWhenFeedbackInputRejected() throws Exception {
    when(recordReviewFeedbackCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Duplicate related item: STORY 3001"));

    MvcResult result = postFeedback("1001", VALID_FEEDBACK_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Duplicate related item: STORY 3001");
  }

  @Test
  @DisplayName("記録したフィードバックの応答では、分類と分類日時はnull（未分類）で返る（UC-SR-008 で応答に追加した項目）")
  void shouldReturnRecordedFeedbackAsUnclassified() throws Exception {
    givenFeedbackRecorded();

    MvcResult result = postFeedback("1001", VALID_FEEDBACK_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> body =
        JsonPath.read(result.getResponse().getContentAsString(), "$");
    assertThat(body.get("category")).isNull();
    assertThat(body.get("classifiedAt")).isNull();
  }

  // ---- UC-SR-008 フィードバックを分類する ----

  private static final SnowflakeId FEEDBACK_ID_2 = SnowflakeId.of(9502L);
  private static final LocalDateTime CLASSIFIED_AT = LocalDateTime.of(2026, 12, 13, 14, 0);

  private static String classificationBody(String feedbackIdsJson, String category) {
    return """
        {"actorEmployeeId":"8001","feedbackIds":%s,"category":"%s"}
        """
        .formatted(feedbackIdsJson, category);
  }

  private static final String VALID_CLASSIFICATION_BODY =
      classificationBody("[\"9501\",\"9502\"]", "BUG");

  private MvcResult putClassification(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put(
                    "/api/v1/sprints/" + sprintId + "/sprint-review/feedbacks/classification")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static ReviewFeedback classifiedFeedback(
      SnowflakeId id, ReviewFeedbackCategory category) {
    ReviewFeedback feedback =
        ReviewFeedback.record(
            id,
            REVIEW_ID,
            "検索結果の並び順を関連度順にしてほしい",
            "顧客 花子",
            null,
            List.of(),
            List.of(),
            SnowflakeId.of(8501L),
            RECORDED_AT);
    feedback.classify(category, CLASSIFIED_AT);
    return feedback;
  }

  private void givenClassified(ReviewFeedbackCategory category) {
    List<SnowflakeId> ids = List.of(FEEDBACK_ID, FEEDBACK_ID_2);
    when(classifyReviewFeedbackCommandService.execute(any())).thenReturn(ids);
    when(sprintReviewQueryService.findFeedbacksByIds(ids))
        .thenReturn(
            List.of(
                classifiedFeedback(FEEDBACK_ID, category),
                classifiedFeedback(FEEDBACK_ID_2, category)));
  }

  @Test
  @DisplayName("分類したとき、200で分類したフィードバックを指定した順に返す（IDは文字列、分類はコード値、基本フロー7・8）")
  void shouldReturnClassifiedFeedbacks() throws Exception {
    givenClassified(ReviewFeedbackCategory.BUG);

    MvcResult result = putClassification("1001", VALID_CLASSIFICATION_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].id")).containsExactly("9501", "9502");
    assertThat(JsonPath.<List<String>>read(json, "$[*].category")).containsExactly("BUG", "BUG");
    assertThat(LocalDateTime.parse(JsonPath.<String>read(json, "$[0].classifiedAt")))
        .isEqualTo(CLASSIFIED_AT);
    assertThat(JsonPath.<String>read(json, "$[0].content"))
        .isEqualTo("検索結果の並び順を関連度順にしてほしい");
  }

  @Test
  @DisplayName("分類したとき、パスのSprint ID・操作者・フィードバックID（指定した順）・分類（enum定数）をコマンドに渡す")
  void shouldPassClassificationToCommand() throws Exception {
    givenClassified(ReviewFeedbackCategory.BUG);

    putClassification("1001", VALID_CLASSIFICATION_BODY);

    ArgumentCaptor<ClassifyReviewFeedbackCommand> captor =
        ArgumentCaptor.forClass(ClassifyReviewFeedbackCommand.class);
    verify(classifyReviewFeedbackCommandService).execute(captor.capture());
    ClassifyReviewFeedbackCommand command = captor.getValue();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.feedbackIds()).containsExactly(FEEDBACK_ID, FEEDBACK_ID_2);
    assertThat(command.category()).isEqualTo(ReviewFeedbackCategory.BUG);
  }

  @ParameterizedTest(name = "分類のコード値 {0} を受け付ける")
  @EnumSource(ReviewFeedbackCategory.class)
  @DisplayName("7種類の分類のコード値はいずれも受け付け、同じenum定数でコマンドに渡す（制約1）")
  void shouldAcceptEveryCategoryCode(ReviewFeedbackCategory category) throws Exception {
    givenClassified(category);

    MvcResult result =
        putClassification("1001", classificationBody("[\"9501\",\"9502\"]", category.name()));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    ArgumentCaptor<ClassifyReviewFeedbackCommand> captor =
        ArgumentCaptor.forClass(ClassifyReviewFeedbackCommand.class);
    verify(classifyReviewFeedbackCommandService).execute(captor.capture());
    assertThat(captor.getValue().category()).isEqualTo(category);
  }

  /** 分類リクエストの項目を 1 つだけ欠いた、または不正にした本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> invalidClassificationBodies() {
    return Stream.of(
        Arguments.of(
            "actorEmployeeIdを省略", "{\"feedbackIds\":[\"9501\"],\"category\":\"BUG\"}"),
        Arguments.of(
            "actorEmployeeIdが空白",
            "{\"actorEmployeeId\":\" \",\"feedbackIds\":[\"9501\"],\"category\":\"BUG\"}"),
        Arguments.of(
            "操作者IDが数値でない",
            "{\"actorEmployeeId\":\"abc\",\"feedbackIds\":[\"9501\"],\"category\":\"BUG\"}"),
        Arguments.of(
            "feedbackIdsを省略", "{\"actorEmployeeId\":\"8001\",\"category\":\"BUG\"}"),
        Arguments.of("feedbackIdsが空の一覧", classificationBody("[]", "BUG")),
        Arguments.of("feedbackIdsの要素がnull", classificationBody("[null]", "BUG")),
        Arguments.of("feedbackIdsの要素が空白", classificationBody("[\" \"]", "BUG")),
        Arguments.of("feedbackIdsの要素が数値でない", classificationBody("[\"9501\",\"abc\"]", "BUG")),
        Arguments.of(
            "分類を省略", "{\"actorEmployeeId\":\"8001\",\"feedbackIds\":[\"9501\"]}"),
        Arguments.of("分類が空文字", classificationBody("[\"9501\"]", "")),
        Arguments.of("分類が空白", classificationBody("[\"9501\"]", " ")),
        Arguments.of("分類が定義にないコード値", classificationBody("[\"9501\"]", "FEATURE_REQUEST")),
        Arguments.of("分類のコード値が小文字", classificationBody("[\"9501\"]", "bug")),
        Arguments.of(
            "分類に表示ラベルを指定（ADR-003 コード値で受け取る）",
            classificationBody("[\"9501\"]", ReviewFeedbackCategory.BUG.label())));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidClassificationBodies")
  @DisplayName("分類リクエストが不正なとき、400のProblem Detailsとなりコマンドは実行されない（制約1、不正な入力は400）")
  void shouldRejectInvalidClassificationRequest(String caseName, String body) throws Exception {
    MvcResult result = putClassification("1001", body);

    assertProblem(result, 400);
    verifyNoInteractions(classifyReviewFeedbackCommandService);
  }

  @Test
  @DisplayName("分類のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectClassificationWithNonNumericSprintId() throws Exception {
    MvcResult result = putClassification("abc", VALID_CLASSIFICATION_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(classifyReviewFeedbackCommandService);
  }

  @Test
  @DisplayName("フィードバックIDの重複など入力の照合に失敗したとき、400のProblem Detailsで理由を返す")
  void shouldReturnBadRequestWhenClassificationInputRejected() throws Exception {
    when(classifyReviewFeedbackCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Duplicate feedback: 9501"));

    MvcResult result = putClassification("1001", VALID_CLASSIFICATION_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Duplicate feedback: 9501");
  }

  @Test
  @DisplayName("Sprint Review・Sprint・フィードバックが存在しないとき、分類は404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenClassifyingMissingFeedback() throws Exception {
    when(classifyReviewFeedbackCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Review feedback not found: 9501"));

    MvcResult result = putClassification("1001", VALID_CLASSIFICATION_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPOでないとき、分類は403のProblem Detailsを返す（制約2）")
  void shouldReturnForbiddenWhenClassifyingByNonProductOwner() throws Exception {
    when(classifyReviewFeedbackCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only the Product Owner can classify"));

    MvcResult result = putClassification("1001", VALID_CLASSIFICATION_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("同時の分類でフィードバックのversionが競合したとき、409のProblem Detailsを返す（楽観ロック）")
  void shouldReturnConflictOnFeedbackOptimisticLockFailure() throws Exception {
    when(classifyReviewFeedbackCommandService.execute(any()))
        .thenThrow(new ObjectOptimisticLockingFailureException(ReviewFeedback.class, FEEDBACK_ID));

    MvcResult result = putClassification("1001", VALID_CLASSIFICATION_BODY);

    assertProblem(result, 409);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Review feedback was updated by another request");
  }

  @Test
  @DisplayName("Sprint Reviewのversionが競合したときの409の理由は、従来の文言のまま変わらない")
  void shouldKeepSprintReviewOptimisticLockMessage() throws Exception {
    when(prepareSprintReviewCommandService.execute(any()))
        .thenThrow(new ObjectOptimisticLockingFailureException(SprintReview.class, REVIEW_ID));

    MvcResult result = postPreparation("1001", VALID_PREPARE_BODY);

    assertProblem(result, 409);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Sprint Review was updated by another request");
  }

  // ---- UC-SR-009 フィードバックの対応方針を決定する ----

  private static final SnowflakeId DISPOSITION_ID = SnowflakeId.of(9701L);
  private static final LocalDateTime DECIDED_AT = LocalDateTime.of(2026, 12, 13, 14, 0);
  private static final String DISPOSITION_REASON = "Product Goal の検索体験の改善に直結するため";

  private static String dispositionBody(
      String disposition,
      @Nullable String reason,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems) {
    StringBuilder json =
        new StringBuilder("{\"actorEmployeeId\":\"8001\",\"disposition\":\"")
            .append(disposition)
            .append('"');
    if (reason != null) {
      json.append(",\"reason\":\"").append(reason).append('"');
    }
    if (confirmationTarget != null) {
      json.append(",\"confirmationTarget\":\"").append(confirmationTarget).append('"');
    }
    if (confirmationItems != null) {
      json.append(",\"confirmationItems\":\"").append(confirmationItems).append('"');
    }
    return json.append('}').toString();
  }

  private static final String VALID_DISPOSITION_BODY =
      dispositionBody("ADD_BACKLOG", DISPOSITION_REASON, null, null);

  private MvcResult putDisposition(String sprintId, String feedbackId, String body)
      throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put(
                    "/api/v1/sprints/"
                        + sprintId
                        + "/sprint-review/feedbacks/"
                        + feedbackId
                        + "/disposition")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static ReviewFeedbackDisposition decidedDisposition(
      ReviewFeedbackDispositionType type,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems) {
    return ReviewFeedbackDisposition.decide(
        DISPOSITION_ID,
        FEEDBACK_ID,
        type,
        DISPOSITION_REASON,
        confirmationTarget,
        confirmationItems,
        SnowflakeId.of(8001L),
        DECIDED_AT);
  }

  private void givenDecided(ReviewFeedbackDisposition disposition) {
    when(decideReviewFeedbackDispositionCommandService.execute(any())).thenReturn(DISPOSITION_ID);
    when(sprintReviewQueryService.findDispositionById(DISPOSITION_ID))
        .thenReturn(Optional.of(disposition));
  }

  private void givenDecided(ReviewFeedbackDispositionType type) {
    givenDecided(
        type == ReviewFeedbackDispositionType.NEED_INFO
            ? decidedDisposition(type, "顧客 花子", "利用場面")
            : decidedDisposition(type, null, null));
  }

  private DecideReviewFeedbackDispositionCommand capturedDispositionCommand() {
    ArgumentCaptor<DecideReviewFeedbackDispositionCommand> captor =
        ArgumentCaptor.forClass(DecideReviewFeedbackDispositionCommand.class);
    verify(decideReviewFeedbackDispositionCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("対応方針を決定したとき、200で決定した対応方針を返す（ID・フィードバックID・判断者は文字列、方針はコード値、基本フロー9）")
  void shouldReturnDecidedDisposition() throws Exception {
    givenDecided(decidedDisposition(ReviewFeedbackDispositionType.ADD_BACKLOG, null, null));

    MvcResult result = putDisposition("1001", "9501", VALID_DISPOSITION_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo("9701");
    assertThat(JsonPath.<String>read(json, "$.feedbackId")).isEqualTo("9501");
    assertThat(JsonPath.<String>read(json, "$.disposition")).isEqualTo("ADD_BACKLOG");
    assertThat(JsonPath.<String>read(json, "$.reason")).isEqualTo(DISPOSITION_REASON);
    assertThat(JsonPath.<String>read(json, "$.decidedBy")).isEqualTo("8001");
    assertThat(LocalDateTime.parse(JsonPath.<String>read(json, "$.createdAt")))
        .isEqualTo(DECIDED_AT);
    Map<String, Object> body = JsonPath.read(json, "$");
    assertThat(body.get("updatedAt")).isNull();
    assertThat(body.get("confirmationTarget")).isNull();
    assertThat(body.get("confirmationItems")).isNull();
  }

  @Test
  @DisplayName("NEED_INFOを決定したとき、応答に確認対象者と確認事項を含む（代替フロー6b）")
  void shouldReturnConfirmationForNeedInfo() throws Exception {
    givenDecided(decidedDisposition(ReviewFeedbackDispositionType.NEED_INFO, "顧客 花子", "利用場面"));

    MvcResult result =
        putDisposition(
            "1001", "9501", dispositionBody("NEED_INFO", DISPOSITION_REASON, "顧客 花子", "利用場面"));

    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.disposition")).isEqualTo("NEED_INFO");
    assertThat(JsonPath.<String>read(json, "$.confirmationTarget")).isEqualTo("顧客 花子");
    assertThat(JsonPath.<String>read(json, "$.confirmationItems")).isEqualTo("利用場面");
  }

  @Test
  @DisplayName("対応方針を決定したとき、パスのSprint ID・フィードバックIDと本文の操作者・方針（enum定数）・判断理由をコマンドに渡す（確認項目の省略はnull）")
  void shouldPassDispositionToCommand() throws Exception {
    givenDecided(ReviewFeedbackDispositionType.ADD_BACKLOG);

    putDisposition("1001", "9501", VALID_DISPOSITION_BODY);

    DecideReviewFeedbackDispositionCommand command = capturedDispositionCommand();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.feedbackId()).isEqualTo(SnowflakeId.of(9501L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.disposition()).isEqualTo(ReviewFeedbackDispositionType.ADD_BACKLOG);
    assertThat(command.reason()).isEqualTo(DISPOSITION_REASON);
    assertThat(command.confirmationTarget()).isNull();
    assertThat(command.confirmationItems()).isNull();
  }

  @Test
  @DisplayName("NEED_INFOを決定したとき、確認対象者と確認事項をコマンドに渡す（代替フロー6b）")
  void shouldPassConfirmationToCommand() throws Exception {
    givenDecided(ReviewFeedbackDispositionType.NEED_INFO);

    putDisposition(
        "1001", "9501", dispositionBody("NEED_INFO", DISPOSITION_REASON, "顧客 花子", "利用場面"));

    DecideReviewFeedbackDispositionCommand command = capturedDispositionCommand();
    assertThat(command.disposition()).isEqualTo(ReviewFeedbackDispositionType.NEED_INFO);
    assertThat(command.confirmationTarget()).isEqualTo("顧客 花子");
    assertThat(command.confirmationItems()).isEqualTo("利用場面");
  }

  @ParameterizedTest(name = "対応方針のコード値 {0} を受け付ける")
  @EnumSource(ReviewFeedbackDispositionType.class)
  @DisplayName("6種類の対応方針のコード値はいずれも受け付け、同じenum定数でコマンドに渡す（INF-SR-13）")
  void shouldAcceptEveryDispositionCode(ReviewFeedbackDispositionType type) throws Exception {
    givenDecided(type);
    String body =
        type == ReviewFeedbackDispositionType.NEED_INFO
            ? dispositionBody(type.name(), DISPOSITION_REASON, "顧客 花子", "利用場面")
            : dispositionBody(type.name(), DISPOSITION_REASON, null, null);

    MvcResult result = putDisposition("1001", "9501", body);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedDispositionCommand().disposition()).isEqualTo(type);
  }

  /** 対応方針リクエストの項目を 1 つだけ欠いた、または不正にした本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> invalidDispositionBodies() {
    return Stream.of(
        Arguments.of(
            "actorEmployeeIdを省略",
            "{\"disposition\":\"HOLD\",\"reason\":\"" + DISPOSITION_REASON + "\"}"),
        Arguments.of(
            "actorEmployeeIdが空白",
            "{\"actorEmployeeId\":\" \",\"disposition\":\"HOLD\",\"reason\":\"理由\"}"),
        Arguments.of(
            "操作者IDが数値でない",
            "{\"actorEmployeeId\":\"abc\",\"disposition\":\"HOLD\",\"reason\":\"理由\"}"),
        Arguments.of(
            "対応方針を省略", "{\"actorEmployeeId\":\"8001\",\"reason\":\"理由\"}"),
        Arguments.of("対応方針が空白", dispositionBody(" ", DISPOSITION_REASON, null, null)),
        Arguments.of(
            "対応方針が定義にないコード値", dispositionBody("ACCEPT", DISPOSITION_REASON, null, null)),
        Arguments.of(
            "対応方針がEVT-SR-009・SR-04の値（対応）",
            dispositionBody("対応", DISPOSITION_REASON, null, null)),
        Arguments.of(
            "対応方針のコード値が小文字", dispositionBody("hold", DISPOSITION_REASON, null, null)),
        Arguments.of(
            "対応方針に表示ラベルを指定（ADR-003 コード値で受け取る）",
            dispositionBody(
                ReviewFeedbackDispositionType.ADD_BACKLOG.label(), DISPOSITION_REASON, null, null)),
        Arguments.of("判断理由を省略", dispositionBody("HOLD", null, null, null)),
        Arguments.of("判断理由が空文字", dispositionBody("HOLD", "", null, null)),
        Arguments.of("判断理由が空白", dispositionBody("HOLD", " ", null, null)),
        Arguments.of("NO_ACTIONで判断理由を省略（代替フロー6a）", dispositionBody("NO_ACTION", null, null, null)),
        Arguments.of(
            "確認対象者が最大文字数を超える",
            dispositionBody(
                "NEED_INFO",
                DISPOSITION_REASON,
                "a".repeat(ReviewFeedbackDisposition.CONFIRMATION_TARGET_MAX_LENGTH + 1),
                "利用場面")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidDispositionBodies")
  @DisplayName("対応方針リクエストが不正なとき、400のProblem Detailsとなりコマンドは実行されない（不正な入力は400）")
  void shouldRejectInvalidDispositionRequest(String caseName, String body) throws Exception {
    MvcResult result = putDisposition("1001", "9501", body);

    assertProblem(result, 400);
    verifyNoInteractions(decideReviewFeedbackDispositionCommandService);
  }

  @Test
  @DisplayName("確認対象者が最大文字数ちょうどのとき、受け付けてコマンドを実行する")
  void shouldAcceptConfirmationTargetAtMaxLength() throws Exception {
    givenDecided(ReviewFeedbackDispositionType.NEED_INFO);

    MvcResult result =
        putDisposition(
            "1001",
            "9501",
            dispositionBody(
                "NEED_INFO",
                DISPOSITION_REASON,
                "a".repeat(ReviewFeedbackDisposition.CONFIRMATION_TARGET_MAX_LENGTH),
                "利用場面"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    verify(decideReviewFeedbackDispositionCommandService).execute(any());
  }

  @Test
  @DisplayName("対応方針のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectDispositionWithNonNumericSprintId() throws Exception {
    MvcResult result = putDisposition("abc", "9501", VALID_DISPOSITION_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(decideReviewFeedbackDispositionCommandService);
  }

  @Test
  @DisplayName("対応方針のフィードバックIDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectDispositionWithNonNumericFeedbackId() throws Exception {
    MvcResult result = putDisposition("1001", "abc", VALID_DISPOSITION_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(decideReviewFeedbackDispositionCommandService);
  }

  @Test
  @DisplayName("NEED_INFOの確認項目の欠落など入力の照合に失敗したとき、400のProblem Detailsで理由を返す（代替フロー6b）")
  void shouldReturnBadRequestWhenDispositionInputRejected() throws Exception {
    when(decideReviewFeedbackDispositionCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Confirmation items are required for NEED_INFO"));

    MvcResult result = putDisposition("1001", "9501", VALID_DISPOSITION_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Confirmation items are required for NEED_INFO");
  }

  @Test
  @DisplayName("Sprint Review・Sprint・フィードバックが存在しないとき、対応方針の決定は404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenDecidingMissingFeedback() throws Exception {
    when(decideReviewFeedbackDispositionCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Review feedback not found: 9501"));

    MvcResult result = putDisposition("1001", "9501", VALID_DISPOSITION_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPOでないとき、対応方針の決定は403のProblem Detailsを返す（制約3）")
  void shouldReturnForbiddenWhenDecidingByNonProductOwner() throws Exception {
    when(decideReviewFeedbackDispositionCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only the Product Owner can decide"));

    MvcResult result = putDisposition("1001", "9501", VALID_DISPOSITION_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("同時の初回決定で競合したとき（サービスが状態の不整合を返す）、409のProblem Detailsでその理由を返す（設計判断D9）")
  void shouldReturnConflictWhenDispositionAlreadyDecidedConcurrently() throws Exception {
    when(decideReviewFeedbackDispositionCommandService.execute(any()))
        .thenThrow(
            new IllegalStateException("Review feedback disposition was decided by another request"));

    MvcResult result = putDisposition("1001", "9501", VALID_DISPOSITION_BODY);

    assertProblem(result, 409);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Review feedback disposition was decided by another request");
  }

  @Test
  @DisplayName("同時の決め直しで対応方針のversionが競合したとき、409のProblem Detailsで対応方針の競合を示す理由を返す（楽観ロック）")
  void shouldReturnConflictOnDispositionOptimisticLockFailure() throws Exception {
    when(decideReviewFeedbackDispositionCommandService.execute(any()))
        .thenThrow(
            new ObjectOptimisticLockingFailureException(
                ReviewFeedbackDisposition.class, DISPOSITION_ID));

    MvcResult result = putDisposition("1001", "9501", VALID_DISPOSITION_BODY);

    assertProblem(result, 409);
    String detail = JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
    // 既存の Sprint Review・フィードバックの競合の理由と区別できる、対応方針の競合を示す理由を返す
    assertThat(detail)
        .containsIgnoringCase("disposition")
        .doesNotContain("Sprint Review")
        .isNotEqualTo("Review feedback was updated by another request");
  }

  @Test
  @DisplayName("同時の開始の一意制約違反の409の理由は、従来の文言のまま変わらない（既存の対応付けを維持）")
  void shouldKeepDataIntegrityViolationMessage() throws Exception {
    when(startSprintReviewCommandService.execute(any()))
        .thenThrow(new DataIntegrityViolationException("uk_sprint_reviews_sprint"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 409);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Sprint Review is already started for the sprint");
  }

  // ---- UC-SR-010 フィードバックからバックログ候補を作成する ----

  private static final SnowflakeId CANDIDATE_ID = SnowflakeId.of(9801L);
  private static final LocalDateTime CANDIDATE_CREATED_AT = LocalDateTime.of(2026, 12, 13, 15, 0);
  private static final String CANDIDATE_TITLE = "検索結果を関連度順に並べ替える";
  private static final String CANDIDATE_DESCRIPTION = "ステークホルダーの要望から作成した候補";

  /** 候補リクエストの本文。null の項目は省略する（priority は JSON の数値で送る）。 */
  private static String candidateBody(
      @Nullable String actorEmployeeId,
      @Nullable String type,
      @Nullable String title,
      @Nullable String description,
      @Nullable String priority) {
    StringBuilder json = new StringBuilder("{");
    String separator = "";
    if (actorEmployeeId != null) {
      json.append("\"actorEmployeeId\":\"").append(actorEmployeeId).append('"');
      separator = ",";
    }
    if (type != null) {
      json.append(separator).append("\"type\":\"").append(type).append('"');
      separator = ",";
    }
    if (title != null) {
      json.append(separator).append("\"title\":\"").append(title).append('"');
      separator = ",";
    }
    if (description != null) {
      json.append(separator).append("\"description\":\"").append(description).append('"');
      separator = ",";
    }
    if (priority != null) {
      json.append(separator).append("\"priority\":").append(priority);
    }
    return json.append('}').toString();
  }

  private static String candidateBody(String type, String title) {
    return candidateBody("8001", type, title, CANDIDATE_DESCRIPTION, "2");
  }

  private static final String VALID_CANDIDATE_BODY = candidateBody("STORY", CANDIDATE_TITLE);

  private MvcResult postCandidate(String sprintId, String feedbackId, String body)
      throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/"
                        + sprintId
                        + "/sprint-review/feedbacks/"
                        + feedbackId
                        + "/backlog-candidates")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static BacklogCandidate createdCandidate(
      BacklogCandidateType type, @Nullable String description) {
    return BacklogCandidate.create(
        CANDIDATE_ID, FEEDBACK_ID, type, CANDIDATE_TITLE, description, 2, CANDIDATE_CREATED_AT);
  }

  private void givenCandidateCreated(BacklogCandidate candidate) {
    when(createBacklogCandidateCommandService.execute(any())).thenReturn(CANDIDATE_ID);
    when(sprintReviewQueryService.findBacklogCandidateById(CANDIDATE_ID))
        .thenReturn(Optional.of(candidate));
  }

  private CreateBacklogCandidateCommand capturedCandidateCommand() {
    ArgumentCaptor<CreateBacklogCandidateCommand> captor =
        ArgumentCaptor.forClass(CreateBacklogCandidateCommand.class);
    verify(createBacklogCandidateCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("候補を作成したとき、200で作成した候補を返す（ID・元のフィードバックIDは文字列、種類はコード値、基本フロー9）")
  void shouldReturnCreatedCandidate() throws Exception {
    givenCandidateCreated(createdCandidate(BacklogCandidateType.STORY, CANDIDATE_DESCRIPTION));

    MvcResult result = postCandidate("1001", "9501", VALID_CANDIDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo("9801");
    assertThat(JsonPath.<String>read(json, "$.feedbackId")).isEqualTo("9501");
    assertThat(JsonPath.<String>read(json, "$.type")).isEqualTo("STORY");
    assertThat(JsonPath.<String>read(json, "$.title")).isEqualTo(CANDIDATE_TITLE);
    assertThat(JsonPath.<String>read(json, "$.description")).isEqualTo(CANDIDATE_DESCRIPTION);
    assertThat(JsonPath.<Integer>read(json, "$.priority")).isEqualTo(2);
    assertThat(LocalDateTime.parse(JsonPath.<String>read(json, "$.createdAt")))
        .isEqualTo(CANDIDATE_CREATED_AT);
  }

  @Test
  @DisplayName("説明を省略した候補を作成したとき、応答の説明はnullになる（INF-SR-07 #5 任意）")
  void shouldReturnCandidateWithoutDescription() throws Exception {
    givenCandidateCreated(createdCandidate(BacklogCandidateType.EPIC, null));

    MvcResult result =
        postCandidate("1001", "9501", candidateBody("8001", "EPIC", CANDIDATE_TITLE, null, "2"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
    assertThat(body.get("description")).isNull();
  }

  @Test
  @DisplayName("候補を作成したとき、パスのSprint ID・フィードバックIDと本文の操作者・種類（enum定数）・タイトル・説明・優先順位をコマンドに渡す")
  void shouldPassCandidateToCommand() throws Exception {
    givenCandidateCreated(createdCandidate(BacklogCandidateType.FEATURE, CANDIDATE_DESCRIPTION));

    postCandidate(
        "1001",
        "9501",
        candidateBody("8001", "FEATURE", CANDIDATE_TITLE, CANDIDATE_DESCRIPTION, "3"));

    CreateBacklogCandidateCommand command = capturedCandidateCommand();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.feedbackId()).isEqualTo(SnowflakeId.of(9501L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.type()).isEqualTo(BacklogCandidateType.FEATURE);
    assertThat(command.title()).isEqualTo(CANDIDATE_TITLE);
    assertThat(command.description()).isEqualTo(CANDIDATE_DESCRIPTION);
    assertThat(command.priority()).isEqualTo(3);
  }

  @Test
  @DisplayName("説明を省略したとき、コマンドの説明はnullになる（INF-SR-07 #5 任意）")
  void shouldPassMissingDescriptionAsNull() throws Exception {
    givenCandidateCreated(createdCandidate(BacklogCandidateType.STORY, null));

    postCandidate("1001", "9501", candidateBody("8001", "STORY", CANDIDATE_TITLE, null, "2"));

    assertThat(capturedCandidateCommand().description()).isNull();
  }

  @ParameterizedTest(name = "種類のコード値 {0} を受け付ける")
  @EnumSource(BacklogCandidateType.class)
  @DisplayName("Story・Feature・Epicのコード値はいずれも受け付け、同じenum定数でコマンドに渡す（INF-SR-07 #3、代替フロー3a・3b）")
  void shouldAcceptEveryCandidateTypeCode(BacklogCandidateType type) throws Exception {
    givenCandidateCreated(createdCandidate(type, CANDIDATE_DESCRIPTION));

    MvcResult result = postCandidate("1001", "9501", candidateBody(type.name(), CANDIDATE_TITLE));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedCandidateCommand().type()).isEqualTo(type);
  }

  /** 候補リクエストの項目を 1 つだけ欠いた、または不正にした本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> invalidCandidateBodies() {
    return Stream.of(
        Arguments.of(
            "actorEmployeeIdを省略",
            candidateBody(null, "STORY", CANDIDATE_TITLE, null, "2")),
        Arguments.of(
            "actorEmployeeIdが空白", candidateBody(" ", "STORY", CANDIDATE_TITLE, null, "2")),
        Arguments.of(
            "操作者IDが数値でない", candidateBody("abc", "STORY", CANDIDATE_TITLE, null, "2")),
        Arguments.of("種類を省略", candidateBody("8001", null, CANDIDATE_TITLE, null, "2")),
        Arguments.of("種類が空白", candidateBody("8001", " ", CANDIDATE_TITLE, null, "2")),
        Arguments.of(
            "種類が定義にないコード値（TASK）", candidateBody("8001", "TASK", CANDIDATE_TITLE, null, "2")),
        Arguments.of(
            "種類に表示上の名称（Story）を指定（ADR-003 コード値で受け取る）",
            candidateBody("8001", "Story", CANDIDATE_TITLE, null, "2")),
        Arguments.of(
            "種類のコード値が小文字", candidateBody("8001", "epic", CANDIDATE_TITLE, null, "2")),
        Arguments.of("タイトルを省略", candidateBody("8001", "STORY", null, null, "2")),
        Arguments.of("タイトルが空文字", candidateBody("8001", "STORY", "", null, "2")),
        Arguments.of("タイトルが空白", candidateBody("8001", "STORY", " ", null, "2")),
        Arguments.of(
            "タイトルが最大文字数を超える",
            candidateBody(
                "8001", "STORY", "a".repeat(BacklogCandidate.TITLE_MAX_LENGTH + 1), null, "2")),
        Arguments.of(
            "優先順位を省略（UC-SR-010 基本フロー7・制約2 必須）",
            candidateBody("8001", "STORY", CANDIDATE_TITLE, null, null)),
        Arguments.of(
            "優先順位がnull", candidateBody("8001", "STORY", CANDIDATE_TITLE, null, "null")),
        Arguments.of(
            "優先順位が下限を下回る",
            candidateBody(
                "8001",
                "STORY",
                CANDIDATE_TITLE,
                null,
                String.valueOf(BacklogCandidate.PRIORITY_MIN - 1))));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidCandidateBodies")
  @DisplayName("候補リクエストが不正なとき、400のProblem Detailsとなりコマンドは実行されない（不正な入力は400）")
  void shouldRejectInvalidCandidateRequest(String caseName, String body) throws Exception {
    MvcResult result = postCandidate("1001", "9501", body);

    assertProblem(result, 400);
    verifyNoInteractions(createBacklogCandidateCommandService);
  }

  @Test
  @DisplayName("タイトルが最大文字数ちょうどのとき、受け付けてコマンドを実行する（ADR-002）")
  void shouldAcceptCandidateTitleAtMaxLength() throws Exception {
    givenCandidateCreated(createdCandidate(BacklogCandidateType.STORY, null));

    MvcResult result =
        postCandidate(
            "1001",
            "9501",
            candidateBody(
                "8001", "STORY", "a".repeat(BacklogCandidate.TITLE_MAX_LENGTH), null, "2"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    verify(createBacklogCandidateCommandService).execute(any());
  }

  @Test
  @DisplayName("優先順位が下限ちょうどのとき、受け付けてコマンドを実行する（設計判断D7）")
  void shouldAcceptPriorityAtMin() throws Exception {
    givenCandidateCreated(createdCandidate(BacklogCandidateType.STORY, null));

    MvcResult result =
        postCandidate(
            "1001",
            "9501",
            candidateBody(
                "8001",
                "STORY",
                CANDIDATE_TITLE,
                null,
                String.valueOf(BacklogCandidate.PRIORITY_MIN)));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedCandidateCommand().priority()).isEqualTo(BacklogCandidate.PRIORITY_MIN);
  }

  @Test
  @DisplayName("候補のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectCandidateWithNonNumericSprintId() throws Exception {
    MvcResult result = postCandidate("abc", "9501", VALID_CANDIDATE_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(createBacklogCandidateCommandService);
  }

  @Test
  @DisplayName("候補のフィードバックIDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectCandidateWithNonNumericFeedbackId() throws Exception {
    MvcResult result = postCandidate("1001", "abc", VALID_CANDIDATE_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(createBacklogCandidateCommandService);
  }

  @Test
  @DisplayName("Sprint Review・Sprint・フィードバックが存在しないとき、候補の作成は404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenCreatingCandidateOfMissingFeedback() throws Exception {
    when(createBacklogCandidateCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Review feedback not found: 9501"));

    MvcResult result = postCandidate("1001", "9501", VALID_CANDIDATE_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPOでないとき、候補の作成は403のProblem Detailsを返す（制約3）")
  void shouldReturnForbiddenWhenCreatingCandidateByNonProductOwner() throws Exception {
    when(createBacklogCandidateCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only the Product Owner can create"));

    MvcResult result = postCandidate("1001", "9501", VALID_CANDIDATE_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("対応方針がADD_BACKLOGでないとき（サービスが状態の不整合を返す）、409のProblem Detailsでその理由を返す（前置条件2）")
  void shouldReturnConflictWhenDispositionIsNotAddBacklog() throws Exception {
    when(createBacklogCandidateCommandService.execute(any()))
        .thenThrow(
            new IllegalStateException(
                "Backlog candidate can be created only from feedback decided as ADD_BACKLOG"));

    MvcResult result = postCandidate("1001", "9501", VALID_CANDIDATE_BODY);

    assertProblem(result, 409);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Backlog candidate can be created only from feedback decided as ADD_BACKLOG");
  }

  @Test
  @DisplayName("サービスが入力を拒否したとき、400のProblem Detailsで理由を返す")
  void shouldReturnBadRequestWhenCandidateInputRejected() throws Exception {
    when(createBacklogCandidateCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Backlog candidate title is required"));

    MvcResult result = postCandidate("1001", "9501", VALID_CANDIDATE_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Backlog candidate title is required");
  }

  // ---- UC-SR-011 既存Storyを更新する ----

  private static final SnowflakeId CHANGE_ID_1 = SnowflakeId.of(9801L);
  private static final SnowflakeId CHANGE_ID_2 = SnowflakeId.of(9802L);
  private static final LocalDateTime CHANGED_AT = LocalDateTime.of(2026, 12, 13, 15, 0);
  private static final String CHANGE_CONTENT = "受入条件に「関連度の高い順に並ぶ」を追加する";

  /** 変更 1 件分の JSON（null の項目は省略する）。 */
  private static String storyChangeJson(
      @Nullable String itemType, @Nullable String itemId, @Nullable String changeContent) {
    StringBuilder json = new StringBuilder("{");
    String separator = "";
    if (itemType != null) {
      json.append("\"itemType\":\"").append(itemType).append('"');
      separator = ",";
    }
    if (itemId != null) {
      json.append(separator).append("\"itemId\":\"").append(itemId).append('"');
      separator = ",";
    }
    if (changeContent != null) {
      json.append(separator).append("\"changeContent\":\"").append(changeContent).append('"');
    }
    return json.append('}').toString();
  }

  private static String storyChangesBody(String... changes) {
    return "{\"actorEmployeeId\":\"8001\",\"changes\":[" + String.join(",", changes) + "]}";
  }

  private static final String VALID_STORY_CHANGES_BODY =
      storyChangesBody(storyChangeJson("STORY", "3001", CHANGE_CONTENT));

  private MvcResult postStoryChanges(String sprintId, String feedbackId, String body)
      throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/"
                        + sprintId
                        + "/sprint-review/feedbacks/"
                        + feedbackId
                        + "/story-changes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static ExistingStoryChange recordedChange(
      SnowflakeId id, ReviewFeedbackRelatedItemType type, long itemId, String content) {
    return ExistingStoryChange.record(
        id,
        FEEDBACK_ID,
        new ReviewFeedbackRelatedItem(type, SnowflakeId.of(itemId)),
        content,
        SnowflakeId.of(8001L),
        CHANGED_AT);
  }

  private void givenRecorded(List<ExistingStoryChange> changes) {
    List<SnowflakeId> ids = changes.stream().map(ExistingStoryChange::getId).toList();
    when(updateExistingStoriesCommandService.execute(any())).thenReturn(ids);
    when(sprintReviewQueryService.findStoryChangesByIds(ids)).thenReturn(changes);
  }

  private void givenRecordedOne() {
    givenRecorded(
        List.of(
            recordedChange(
                CHANGE_ID_1, ReviewFeedbackRelatedItemType.STORY, 3001L, CHANGE_CONTENT)));
  }

  private UpdateExistingStoriesCommand capturedStoryChangesCommand() {
    ArgumentCaptor<UpdateExistingStoriesCommand> captor =
        ArgumentCaptor.forClass(UpdateExistingStoriesCommand.class);
    verify(updateExistingStoriesCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("既存Storyの変更を記録したとき、200で記録した変更の一覧を返す（ID・フィードバックID・項目ID・変更者は文字列、種別はコード値、基本フロー8・9）")
  void shouldReturnRecordedStoryChanges() throws Exception {
    givenRecorded(
        List.of(
            recordedChange(CHANGE_ID_1, ReviewFeedbackRelatedItemType.STORY, 3001L, CHANGE_CONTENT),
            recordedChange(CHANGE_ID_2, ReviewFeedbackRelatedItemType.EPIC, 5001L, "Epic の説明を追記")));

    MvcResult result =
        postStoryChanges(
            "1001",
            "9501",
            storyChangesBody(
                storyChangeJson("STORY", "3001", CHANGE_CONTENT),
                storyChangeJson("EPIC", "5001", "Epic の説明を追記")));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].id")).containsExactly("9801", "9802");
    assertThat(JsonPath.<String>read(json, "$[0].feedbackId")).isEqualTo("9501");
    assertThat(JsonPath.<String>read(json, "$[0].itemType")).isEqualTo("STORY");
    assertThat(JsonPath.<String>read(json, "$[0].itemId")).isEqualTo("3001");
    assertThat(JsonPath.<String>read(json, "$[0].changeContent")).isEqualTo(CHANGE_CONTENT);
    assertThat(JsonPath.<String>read(json, "$[0].changedBy")).isEqualTo("8001");
    assertThat(LocalDateTime.parse(JsonPath.<String>read(json, "$[0].changedAt")))
        .isEqualTo(CHANGED_AT);
    assertThat(JsonPath.<String>read(json, "$[1].itemType")).isEqualTo("EPIC");
    assertThat(JsonPath.<String>read(json, "$[1].itemId")).isEqualTo("5001");
  }

  @Test
  @DisplayName("既存Storyの変更を記録したとき、パスのSprint ID・フィードバックIDと本文の操作者・変更（種別のenum定数・項目ID・変更内容）を指定した順でコマンドに渡す")
  void shouldPassStoryChangesToCommand() throws Exception {
    givenRecordedOne();

    postStoryChanges(
        "1001",
        "9501",
        storyChangesBody(
            storyChangeJson("STORY", "3001", CHANGE_CONTENT),
            storyChangeJson("FEATURE", "4001", "Feature の範囲を見直す")));

    UpdateExistingStoriesCommand command = capturedStoryChangesCommand();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.feedbackId()).isEqualTo(SnowflakeId.of(9501L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.changes())
        .extracting(UpdateExistingStoriesCommand.Change::item, UpdateExistingStoriesCommand.Change::changeContent)
        .containsExactly(
            tuple(
                new ReviewFeedbackRelatedItem(
                    ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L)),
                CHANGE_CONTENT),
            tuple(
                new ReviewFeedbackRelatedItem(
                    ReviewFeedbackRelatedItemType.FEATURE, SnowflakeId.of(4001L)),
                "Feature の範囲を見直す"));
  }

  @ParameterizedTest(name = "種別のコード値 {0} を受け付ける")
  @EnumSource(ReviewFeedbackRelatedItemType.class)
  @DisplayName("Story・Feature・Epicのコード値はいずれも受け付け、同じenum定数でコマンドに渡す（ADR-003）")
  void shouldAcceptEveryItemTypeCode(ReviewFeedbackRelatedItemType type) throws Exception {
    givenRecordedOne();

    MvcResult result =
        postStoryChanges(
            "1001", "9501", storyChangesBody(storyChangeJson(type.name(), "3001", CHANGE_CONTENT)));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedStoryChangesCommand().changes().get(0).item().itemType()).isEqualTo(type);
  }

  /** 既存Story更新リクエストの項目を 1 つだけ欠いた、または不正にした本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> invalidStoryChangesBodies() {
    String validChange = storyChangeJson("STORY", "3001", CHANGE_CONTENT);
    return Stream.of(
        Arguments.of("actorEmployeeIdを省略", "{\"changes\":[" + validChange + "]}"),
        Arguments.of(
            "actorEmployeeIdが空白", "{\"actorEmployeeId\":\" \",\"changes\":[" + validChange + "]}"),
        Arguments.of(
            "操作者IDが数値でない", "{\"actorEmployeeId\":\"abc\",\"changes\":[" + validChange + "]}"),
        Arguments.of("changesを省略", "{\"actorEmployeeId\":\"8001\"}"),
        Arguments.of("changesが空", storyChangesBody()),
        Arguments.of("種別を省略", storyChangesBody(storyChangeJson(null, "3001", CHANGE_CONTENT))),
        Arguments.of("種別が空白", storyChangesBody(storyChangeJson(" ", "3001", CHANGE_CONTENT))),
        Arguments.of(
            "種別が定義にないコード値", storyChangesBody(storyChangeJson("TASK", "3001", CHANGE_CONTENT))),
        Arguments.of(
            "種別のコード値が小文字", storyChangesBody(storyChangeJson("story", "3001", CHANGE_CONTENT))),
        Arguments.of(
            "種別に表示ラベルを指定（ADR-003 コード値で受け取る）",
            storyChangesBody(
                storyChangeJson(
                    ReviewFeedbackRelatedItemType.EPIC.label(), "3001", CHANGE_CONTENT))),
        Arguments.of("項目IDを省略", storyChangesBody(storyChangeJson("STORY", null, CHANGE_CONTENT))),
        Arguments.of(
            "項目IDが数値でない", storyChangesBody(storyChangeJson("STORY", "abc", CHANGE_CONTENT))),
        Arguments.of("変更内容を省略", storyChangesBody(storyChangeJson("STORY", "3001", null))),
        Arguments.of("変更内容が空文字", storyChangesBody(storyChangeJson("STORY", "3001", ""))),
        Arguments.of("変更内容が空白", storyChangesBody(storyChangeJson("STORY", "3001", " "))),
        Arguments.of(
            "2件目の変更内容が空白（一括更新の一部だけ不正）",
            storyChangesBody(validChange, storyChangeJson("FEATURE", "4001", " "))));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidStoryChangesBodies")
  @DisplayName("既存Story更新リクエストが不正なとき、400のProblem Detailsとなりコマンドは実行されない（不正なID・入力は400）")
  void shouldRejectInvalidStoryChangesRequest(String caseName, String body) throws Exception {
    MvcResult result = postStoryChanges("1001", "9501", body);

    assertProblem(result, 400);
    verifyNoInteractions(updateExistingStoriesCommandService);
  }

  @Test
  @DisplayName("既存Story更新のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectStoryChangesWithNonNumericSprintId() throws Exception {
    MvcResult result = postStoryChanges("abc", "9501", VALID_STORY_CHANGES_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(updateExistingStoriesCommandService);
  }

  @Test
  @DisplayName("既存Story更新のフィードバックIDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectStoryChangesWithNonNumericFeedbackId() throws Exception {
    MvcResult result = postStoryChanges("1001", "abc", VALID_STORY_CHANGES_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(updateExistingStoriesCommandService);
  }

  @Test
  @DisplayName("対象項目の重複など入力の照合に失敗したとき（サービスが入力の不正を返す）、400のProblem Detailsで理由を返す")
  void shouldReturnBadRequestWhenStoryChangesInputRejected() throws Exception {
    when(updateExistingStoriesCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Duplicate item: STORY 3001"));

    MvcResult result = postStoryChanges("1001", "9501", VALID_STORY_CHANGES_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Duplicate item: STORY 3001");
  }

  @Test
  @DisplayName("Sprint Review・Sprint・フィードバックが存在しないとき、既存Storyの更新は404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenUpdatingStoriesOfMissingFeedback() throws Exception {
    when(updateExistingStoriesCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Review feedback not found: 9501"));

    MvcResult result = postStoryChanges("1001", "9501", VALID_STORY_CHANGES_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPOでないとき、既存Storyの更新は403のProblem Detailsを返す（制約3）")
  void shouldReturnForbiddenWhenUpdatingStoriesByNonProductOwner() throws Exception {
    when(updateExistingStoriesCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only the Product Owner can update"));

    MvcResult result = postStoryChanges("1001", "9501", VALID_STORY_CHANGES_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("対応方針がMODIFY_STORYでないとき（サービスが状態の不整合を返す）、409のProblem Detailsでその理由を返す（前置条件2）")
  void shouldReturnConflictWhenDispositionIsNotModifyStory() throws Exception {
    when(updateExistingStoriesCommandService.execute(any()))
        .thenThrow(
            new IllegalStateException("Review feedback disposition is not MODIFY_STORY: 9501"));

    MvcResult result = postStoryChanges("1001", "9501", VALID_STORY_CHANGES_BODY);

    assertProblem(result, 409);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Review feedback disposition is not MODIFY_STORY: 9501");
  }
  // ---- UC-SR-012 Reviewの決定事項を記録する ----

  private static final SnowflakeId DECISION_ID = SnowflakeId.of(9901L);
  private static final SnowflakeId ACTION_ID_1 = SnowflakeId.of(9911L);
  private static final SnowflakeId ACTION_ID_2 = SnowflakeId.of(9912L);
  private static final LocalDateTime DECISION_RECORDED_AT = LocalDateTime.of(2026, 12, 12, 11, 0);
  private static final String DECISION = "検索結果の並び順は関連度順を既定にする";
  private static final String DECISION_REASON = "ステークホルダー3名が同じ要望を挙げたため";
  private static final String DISCUSSION = "更新日順を残すかを議論し、切り替えで残すことにした";

  /** 必須項目（操作者・決定事項・決定理由）と任意項目（議論内容・継続確認事項）をすべて指定した本文。担当者と期限は差し替えられる。 */
  private static String decisionBody(String assignee, String dueDate) {
    return """
        {"actorEmployeeId":"8001",
         "decision":"%s",
         "reason":"%s",
         "discussion":"%s",
         "actions":[
           {"content":"関連度の算出方法を確認する","assignee":"%s","dueDate":"%s"},
           {"content":"顧客へ結果を共有する"}]}
        """
        .formatted(DECISION, DECISION_REASON, DISCUSSION, assignee, dueDate);
  }

  private static final String VALID_DECISION_BODY = decisionBody("鈴木 開発者", "2026-12-20");

  /** 必須項目だけの本文（議論内容・継続確認事項を省略、代替フロー4a）。 */
  private static final String REQUIRED_ONLY_DECISION_BODY =
      """
      {"actorEmployeeId":"8001","decision":"%s","reason":"%s"}
      """
          .formatted(DECISION, DECISION_REASON);

  private MvcResult postDecision(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/sprint-review/decisions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static ReviewDecision recordedDecision() {
    return ReviewDecision.record(
        DECISION_ID,
        REVIEW_ID,
        DECISION,
        DECISION_REASON,
        DISCUSSION,
        List.of(
            ReviewAction.create(
                ACTION_ID_1,
                REVIEW_ID,
                "関連度の算出方法を確認する",
                "鈴木 開発者",
                LocalDate.of(2026, 12, 20),
                DECISION_RECORDED_AT),
            ReviewAction.create(
                ACTION_ID_2, REVIEW_ID, "顧客へ結果を共有する", null, null, DECISION_RECORDED_AT)),
        SnowflakeId.of(8001L),
        DECISION_RECORDED_AT);
  }

  private void givenDecisionRecorded() {
    when(recordReviewDecisionCommandService.execute(any())).thenReturn(DECISION_ID);
    when(sprintReviewQueryService.findDecisionById(DECISION_ID))
        .thenReturn(Optional.of(recordedDecision()));
  }

  private RecordReviewDecisionCommand capturedDecisionCommand() {
    ArgumentCaptor<RecordReviewDecisionCommand> captor =
        ArgumentCaptor.forClass(RecordReviewDecisionCommand.class);
    verify(recordReviewDecisionCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("決定事項を記録したとき、200で記録した決定事項と継続確認事項を返す（IDは文字列、期限はISO日付、基本フロー7）")
  void shouldRecordDecision() throws Exception {
    givenDecisionRecorded();

    MvcResult result = postDecision("1001", VALID_DECISION_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo("9901");
    assertThat(JsonPath.<String>read(json, "$.sprintReviewId")).isEqualTo("7001");
    assertThat(JsonPath.<String>read(json, "$.decision")).isEqualTo(DECISION);
    assertThat(JsonPath.<String>read(json, "$.reason")).isEqualTo(DECISION_REASON);
    assertThat(JsonPath.<String>read(json, "$.discussion")).isEqualTo(DISCUSSION);
    assertThat(JsonPath.<List<String>>read(json, "$.actions[*].id"))
        .containsExactly("9911", "9912");
    assertThat(JsonPath.<List<String>>read(json, "$.actions[*].content"))
        .containsExactly("関連度の算出方法を確認する", "顧客へ結果を共有する");
    assertThat(JsonPath.<String>read(json, "$.actions[0].assignee")).isEqualTo("鈴木 開発者");
    assertThat(JsonPath.<String>read(json, "$.actions[0].dueDate")).isEqualTo("2026-12-20");
    Map<String, Object> secondAction = JsonPath.read(json, "$.actions[1]");
    assertThat(secondAction.get("assignee")).isNull();
    assertThat(secondAction.get("dueDate")).isNull();
    assertThat(JsonPath.<String>read(json, "$.recordedBy")).isEqualTo("8001");
    assertThat(LocalDateTime.parse(JsonPath.<String>read(json, "$.recordedAt")))
        .isEqualTo(DECISION_RECORDED_AT);
  }

  @Test
  @DisplayName("決定事項を記録したとき、パスのSprint ID・操作者・決定事項・決定理由・議論内容・継続確認事項（並び順どおり、担当者・期限の省略はnull）をコマンドに渡す")
  void shouldPassDecisionToCommand() throws Exception {
    givenDecisionRecorded();

    postDecision("1001", VALID_DECISION_BODY);

    RecordReviewDecisionCommand command = capturedDecisionCommand();
    assertThat(command.sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
    assertThat(command.decision()).isEqualTo(DECISION);
    assertThat(command.reason()).isEqualTo(DECISION_REASON);
    assertThat(command.discussion()).isEqualTo(DISCUSSION);
    assertThat(command.actions())
        .containsExactly(
            new RecordReviewDecisionCommand.Action(
                "関連度の算出方法を確認する", "鈴木 開発者", LocalDate.of(2026, 12, 20)),
            new RecordReviewDecisionCommand.Action("顧客へ結果を共有する", null, null));
  }

  @Test
  @DisplayName("議論内容・継続確認事項を省略したとき、受け付けて継続確認事項は空、議論内容はnullでコマンドに渡す（代替フロー4a）")
  void shouldAcceptDecisionWithRequiredFieldsOnly() throws Exception {
    givenDecisionRecorded();

    MvcResult result = postDecision("1001", REQUIRED_ONLY_DECISION_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    RecordReviewDecisionCommand command = capturedDecisionCommand();
    assertThat(command.actions()).isEmpty();
    assertThat(command.discussion()).isNull();
  }

  @Test
  @DisplayName("継続確認事項に空の一覧を送ったとき、受け付けて継続確認事項なしでコマンドに渡す（代替フロー4a）")
  void shouldAcceptEmptyActions() throws Exception {
    givenDecisionRecorded();

    MvcResult result =
        postDecision(
            "1001",
            """
            {"actorEmployeeId":"8001","decision":"%s","reason":"%s","actions":[]}
            """
                .formatted(DECISION, DECISION_REASON));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(capturedDecisionCommand().actions()).isEmpty();
  }

  @Test
  @DisplayName("担当者が最大文字数（ReviewAction.ASSIGNEE_MAX_LENGTH）ちょうどのとき、受け付けてコマンドを実行する（ADR-002）")
  void shouldAcceptAssigneeAtMaxLength() throws Exception {
    givenDecisionRecorded();

    MvcResult result =
        postDecision(
            "1001", decisionBody("a".repeat(ReviewAction.ASSIGNEE_MAX_LENGTH), "2026-12-20"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    verify(recordReviewDecisionCommandService).execute(any());
  }

  /** 決定事項記録リクエストの項目を 1 つだけ欠いた、または不正にした本文（それ以外は受け付けられる内容）。 */
  static Stream<Arguments> invalidDecisionBodies() {
    return Stream.of(
        Arguments.of(
            "actorEmployeeIdを省略", "{\"decision\":\"決定\",\"reason\":\"理由\"}"),
        Arguments.of(
            "actorEmployeeIdが空白",
            "{\"actorEmployeeId\":\" \",\"decision\":\"決定\",\"reason\":\"理由\"}"),
        Arguments.of(
            "操作者IDが数値でない",
            VALID_DECISION_BODY.replace(
                "\"actorEmployeeId\":\"8001\"", "\"actorEmployeeId\":\"abc\"")),
        Arguments.of("決定事項を省略", "{\"actorEmployeeId\":\"8001\",\"reason\":\"理由\"}"),
        Arguments.of(
            "決定事項が空白",
            "{\"actorEmployeeId\":\"8001\",\"decision\":\" \",\"reason\":\"理由\"}"),
        Arguments.of(
            "決定理由を省略（制約1）", "{\"actorEmployeeId\":\"8001\",\"decision\":\"決定\"}"),
        Arguments.of(
            "決定理由が空白（制約1）",
            "{\"actorEmployeeId\":\"8001\",\"decision\":\"決定\",\"reason\":\" \"}"),
        Arguments.of(
            "継続確認事項の要素がnull",
            "{\"actorEmployeeId\":\"8001\",\"decision\":\"決定\",\"reason\":\"理由\","
                + "\"actions\":[null]}"),
        Arguments.of(
            "継続確認事項の確認事項を省略",
            "{\"actorEmployeeId\":\"8001\",\"decision\":\"決定\",\"reason\":\"理由\","
                + "\"actions\":[{\"assignee\":\"鈴木 開発者\"}]}"),
        Arguments.of(
            "継続確認事項の確認事項が空白",
            "{\"actorEmployeeId\":\"8001\",\"decision\":\"決定\",\"reason\":\"理由\","
                + "\"actions\":[{\"content\":\" \"}]}"),
        Arguments.of(
            "担当者が最大文字数を超える",
            decisionBody("a".repeat(ReviewAction.ASSIGNEE_MAX_LENGTH + 1), "2026-12-20")),
        Arguments.of("期限が日付の形式でない", decisionBody("鈴木 開発者", "来週金曜")),
        Arguments.of("期限が存在しない日付", decisionBody("鈴木 開発者", "2026-13-45")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidDecisionBodies")
  @DisplayName("決定事項記録リクエストが不正なとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectInvalidDecisionRequest(String caseName, String body) throws Exception {
    MvcResult result = postDecision("1001", body);

    assertProblem(result, 400);
    verifyNoInteractions(recordReviewDecisionCommandService);
  }

  @Test
  @DisplayName("決定事項記録のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectDecisionWithNonNumericSprintId() throws Exception {
    MvcResult result = postDecision("abc", VALID_DECISION_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(recordReviewDecisionCommandService);
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていない・Sprintが存在しないとき、決定事項記録は404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenRecordingDecisionOfUnstartedReview() throws Exception {
    when(recordReviewDecisionCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Review not found for sprint: 1001"));

    MvcResult result = postDecision("1001", VALID_DECISION_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPO・SMでないとき、決定事項記録は403のProblem Detailsを返す")
  void shouldReturnForbiddenWhenRecordingDecisionByNonPoOrSm() throws Exception {
    when(recordReviewDecisionCommandService.execute(any()))
        .thenThrow(
            new SprintReviewPermissionDeniedException(
                "Only the Product Owner or Scrum Master of the team can record Review decisions"));

    MvcResult result = postDecision("1001", VALID_DECISION_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("Sprint Reviewが開催中でないとき、決定事項記録は409のProblem Detailsを返す（前置条件「実施中」）")
  void shouldReturnConflictWhenRecordingDecisionNotInProgress() throws Exception {
    when(recordReviewDecisionCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Sprint Review is not in progress"));

    MvcResult result = postDecision("1001", VALID_DECISION_BODY);

    assertProblem(result, 409);
  }

  @Test
  @DisplayName("サービスが入力を拒否したとき、決定事項記録は400のProblem Detailsで理由を返す")
  void shouldReturnBadRequestWhenDecisionInputRejected() throws Exception {
    when(recordReviewDecisionCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Review decision reason is required"));

    MvcResult result = postDecision("1001", VALID_DECISION_BODY);

    assertProblem(result, 400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Review decision reason is required");
  }
  // ---- UC-SR-013 Sprint Reviewを終了する ----

  private static final LocalDateTime ENDED_AT = LocalDateTime.of(2026, 12, 12, 17, 0);

  private MvcResult postCompletion(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/sprint-review/completion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  /** 開催中から終了した、完了の Sprint Review。 */
  private static SprintReview completedReview() {
    SprintReview review =
        SprintReview.start(
            REVIEW_ID,
            SnowflakeId.of(1001L),
            LocalDate.of(2026, 12, 10),
            LocalDateTime.of(2026, 12, 10, 9, 30));
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
    review.end(ENDED_AT);
    return review;
  }

  @Test
  @DisplayName("終了したとき、200で完了（COMPLETED、コード値）のSprint Reviewを返す（IDは文字列、基本フロー7）")
  void shouldReturnCompletedReview() throws Exception {
    when(endSprintReviewCommandService.execute(any())).thenReturn(REVIEW_ID);
    when(sprintReviewQueryService.findById(REVIEW_ID)).thenReturn(Optional.of(completedReview()));

    MvcResult result = postCompletion("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo(String.valueOf(REVIEW_ID.value()));
    assertThat(JsonPath.<String>read(json, "$.sprintId")).isEqualTo("1001");
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName("終了したとき、パスのSprint IDと本文の操作者IDをコマンドに渡す")
  void shouldPassIdsToEndCommand() throws Exception {
    when(endSprintReviewCommandService.execute(any())).thenReturn(REVIEW_ID);
    when(sprintReviewQueryService.findById(REVIEW_ID)).thenReturn(Optional.of(completedReview()));

    postCompletion("1001", VALID_BODY);

    ArgumentCaptor<EndSprintReviewCommand> captor =
        ArgumentCaptor.forClass(EndSprintReviewCommand.class);
    verify(endSprintReviewCommandService).execute(captor.capture());
    assertThat(captor.getValue().sprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(captor.getValue().actorEmployeeId()).isEqualTo(SnowflakeId.of(8001L));
  }

  static Stream<Arguments> invalidCompletionRequests() {
    return Stream.of(
        Arguments.of("操作者IDが無い", "{}"),
        Arguments.of("操作者IDが空白", "{\"actorEmployeeId\":\" \"}"),
        Arguments.of("操作者IDが数値でない", "{\"actorEmployeeId\":\"abc\"}"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidCompletionRequests")
  @DisplayName("終了の本文が不正なとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectInvalidCompletionRequest(String caseName, String body) throws Exception {
    MvcResult result = postCompletion("1001", body);

    assertProblem(result, 400);
    verifyNoInteractions(endSprintReviewCommandService);
  }

  @Test
  @DisplayName("終了のSprint IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldRejectCompletionWithNonNumericSprintId() throws Exception {
    MvcResult result = postCompletion("abc", VALID_BODY);

    assertProblem(result, 400);
    verifyNoInteractions(endSprintReviewCommandService);
  }

  @Test
  @DisplayName("Sprint Review・Sprintが存在しないとき、終了は404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenEndingMissingReview() throws Exception {
    when(endSprintReviewCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Review not found for sprint: 1001"));

    MvcResult result = postCompletion("1001", VALID_BODY);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("操作者がPO/SMでないとき、終了は403のProblem Detailsを返す（制約1）")
  void shouldReturnForbiddenWhenEndingByNonPoOrSm() throws Exception {
    when(endSprintReviewCommandService.execute(any()))
        .thenThrow(new SprintReviewPermissionDeniedException("Only PO or SM can end"));

    MvcResult result = postCompletion("1001", VALID_BODY);

    assertProblem(result, 403);
  }

  @Test
  @DisplayName("Sprint Reviewが開催中でないとき、終了は409のProblem Detailsでその理由を返す（前置条件「実施中」）")
  void shouldReturnConflictWhenEndingNotInProgress() throws Exception {
    when(endSprintReviewCommandService.execute(any()))
        .thenThrow(
            new IllegalStateException(
                "Sprint Review can only be ended while the Sprint Review is in progress"));

    MvcResult result = postCompletion("1001", VALID_BODY);

    assertProblem(result, 409);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Sprint Review can only be ended while the Sprint Review is in progress");
  }

  @Test
  @DisplayName("同時の終了でversionが競合したとき、409のProblem Detailsを返す（楽観ロック）")
  void shouldReturnConflictOnOptimisticLockFailureWhenEnding() throws Exception {
    when(endSprintReviewCommandService.execute(any()))
        .thenThrow(new ObjectOptimisticLockingFailureException(SprintReview.class, REVIEW_ID));

    MvcResult result = postCompletion("1001", VALID_BODY);

    assertProblem(result, 409);
  }
}
