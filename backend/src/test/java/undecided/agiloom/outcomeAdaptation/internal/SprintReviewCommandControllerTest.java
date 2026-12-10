package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintReviewCommandControllerのテスト（UC-SR-001 開始、UC-SR-002 準備、UC-SR-003 参加者登録）")
class SprintReviewCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"actorEmployeeId":"8001"}
      """;

  @Mock private StartSprintReviewCommandService startSprintReviewCommandService;
  @Mock private PrepareSprintReviewCommandService prepareSprintReviewCommandService;
  @Mock private RegisterReviewParticipantsCommandService registerReviewParticipantsCommandService;
  @Mock private SprintReviewQueryService sprintReviewQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    SprintReviewCommandController controller =
        new SprintReviewCommandController(
            startSprintReviewCommandService,
            prepareSprintReviewCommandService,
            registerReviewParticipantsCommandService,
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
}
