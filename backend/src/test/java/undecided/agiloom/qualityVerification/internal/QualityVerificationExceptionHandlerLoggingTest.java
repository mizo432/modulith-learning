package undecided.agiloom.qualityVerification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 品質検証の API の業務エラーのログのテスト（UC-QL-001・UC-QL-002、spec1033-task.md・spec1034-task.md「業務エラーはメッセージID付きで WARN
 * を境界で記録」）。
 *
 * <p>QualityVerificationExceptionHandler が 400・403・404・409 に変換するすべての分岐で、ハンドラの logger に WARN のイベントが 1 件だけ
 * 記録され、そのメッセージにメッセージID（log-messages.properties に登録した ID）が含まれることを確かめる。ID が未登録のときに
 * LogIdBasedLogger が出す {@code UNDEFINED-MESSAGE} を含まないことも確かめ、ID の登録漏れを検出する。例外オブジェクトを渡さず
 * （スタックトレースを業務エラーのログに出さない）、DB のメッセージも含めない（docs/plans/issue-1033-plan.md D10）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("QualityVerificationExceptionHandlerの業務エラーのWARNログのテスト（UC-QL-001）")
class QualityVerificationExceptionHandlerLoggingTest {

  private static final String SCRUM_TEAM_ID = "2001";
  private static final String INVALID_INPUT_ID = "w.ag.ql.2001";
  private static final String PERMISSION_DENIED_ID = "w.ag.ql.2002";
  private static final String ALREADY_DEFINED_ID = "w.ag.ql.2003";
  private static final String NOT_FOUND_ID = "w.ag.ql.2004";
  private static final String CONCURRENTLY_UPDATED_ID = "w.ag.ql.2005";
  private static final String VALID_BODY =
      "{\"actorEmployeeId\":\"8001\",\"title\":\"チームAの完成の定義\","
          + "\"criteria\":[\"コードレビュー済み\",\"単体テスト合格\"]}";
  private static final String VALID_UPDATE_BODY =
      "{\"actorEmployeeId\":\"8001\",\"criteria\":[\"結合テスト合格\",\"コードレビュー済み\"]}";

  @Mock private DefineDefinitionOfDoneCommandService defineDefinitionOfDoneCommandService;
  @Mock private UpdateDefinitionOfDoneCommandService updateDefinitionOfDoneCommandService;

  private MockMvc mockMvc;
  private Logger logger;
  private ListAppender<ILoggingEvent> appender;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new DefinitionOfDoneCommandController(
                    defineDefinitionOfDoneCommandService, updateDefinitionOfDoneCommandService))
            .setControllerAdvice(new QualityVerificationExceptionHandler())
            .build();
    logger = (Logger) LoggerFactory.getLogger(QualityVerificationExceptionHandler.class);
    appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    logger.setLevel(Level.DEBUG);
  }

  @AfterEach
  void tearDown() {
    logger.detachAppender(appender);
    logger.setLevel(null);
  }

  private MvcResult post(String scrumTeamId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/scrum-teams/" + scrumTeamId + "/definition-of-done")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(String body) throws Exception {
    return post(SCRUM_TEAM_ID, body);
  }

  /** ハンドラの logger に、指定したメッセージID を含む WARN のイベントが 1 件だけ記録されたことを確かめ、そのメッセージを返す。 */
  private String assertSingleWarnWithId(String messageId) {
    assertThat(appender.list).hasSize(1);
    ILoggingEvent event = appender.list.get(0);
    assertThat(event.getLevel()).isEqualTo(Level.WARN);
    assertThat(event.getFormattedMessage())
        .contains(messageId)
        .doesNotContain("UNDEFINED-MESSAGE");
    assertThat(event.getThrowableProxy()).isNull();
    return event.getFormattedMessage();
  }

  @Test
  @DisplayName("リクエストの検証エラー（完成基準の項目なし）で400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnValidationError() throws Exception {
    MvcResult result =
        post("{\"actorEmployeeId\":\"8001\",\"title\":\"チームAの完成の定義\",\"criteria\":[]}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains("criteria");
  }

  @Test
  @DisplayName("本文がJSONとして読めず400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnMalformedBody() throws Exception {
    MvcResult result = post("{\"criteria\":");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("ドメインが入力を拒否して400を返すとき、入力不正のメッセージIDと拒否の理由を含むWARNを1件記録する")
  void shouldWarnOnDomainRejection() throws Exception {
    String reason = "Definition of done criteria must not be blank";
    when(defineDefinitionOfDoneCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException(reason));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains(reason);
  }

  @Test
  @DisplayName("スクラムチームIDが数値でなく400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnNonNumericId() throws Exception {
    MvcResult result = post("abc", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("操作者がSMでも開発者でもなく403を返すとき、権限なしのメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnPermissionDenied() throws Exception {
    when(defineDefinitionOfDoneCommandService.execute(any()))
        .thenThrow(
            new QualityVerificationPermissionDeniedException(
                "Only the scrum master or developers of the team can define the definition of done"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertSingleWarnWithId(PERMISSION_DENIED_ID);
  }

  @Test
  @DisplayName("DoDが定義済みで409を返すとき、定義済みのメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnAlreadyDefined() throws Exception {
    when(defineDefinitionOfDoneCommandService.execute(any()))
        .thenThrow(
              new DefinitionOfDoneAlreadyDefinedException(
                  "Definition of done already defined: team 2001", null));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertSingleWarnWithId(ALREADY_DEFINED_ID);
  }

  @Test
  @DisplayName("一意制約の違反が伝わり409を返すとき、定義済みのメッセージIDを含むWARNを1件記録し、DBのメッセージをログに含めない")
  void shouldWarnOnDataIntegrityViolationWithoutDbMessage() throws Exception {
    when(defineDefinitionOfDoneCommandService.execute(any()))
        .thenThrow(
            new DataIntegrityViolationException(
                "duplicate key value violates unique constraint uk_secret_detail"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(ALREADY_DEFINED_ID))
        .doesNotContainIgnoringCase("duplicate key")
        .doesNotContainIgnoringCase("uk_secret_detail");
  }

  // ---- 更新（UC-QL-002、docs/plans/issue-1034-plan.md D5・D6） ----

  private MvcResult put(String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put(
                    "/api/v1/scrum-teams/" + SCRUM_TEAM_ID + "/definition-of-done")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  @Test
  @DisplayName("更新でDoDが定義されておらず404を返すとき、対象なしのメッセージIDを含むWARNを1件記録する（UC-QL-002 前置条件2）")
  void shouldWarnOnNotFound() throws Exception {
    when(updateDefinitionOfDoneCommandService.execute(any()))
        .thenThrow(new DefinitionOfDoneNotFoundException("Definition of done not found: team 2001"));

    MvcResult result = put(VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertSingleWarnWithId(NOT_FOUND_ID);
  }

  @Test
  @DisplayName("更新で楽観ロックの競合が伝わり409を返すとき、同時更新のメッセージIDを含むWARNを1件記録し、定義済みのメッセージIDにせず、例外のメッセージをログに含めない")
  void shouldWarnOnOptimisticLockFailureWithoutExceptionMessage() throws Exception {
    when(updateDefinitionOfDoneCommandService.execute(any()))
        .thenThrow(
            new OptimisticLockingFailureException(
                "Row was updated or deleted by another transaction: secret_detail"));

    MvcResult result = put(VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(CONCURRENTLY_UPDATED_ID))
        .doesNotContain(ALREADY_DEFINED_ID)
        .doesNotContainIgnoringCase("another transaction")
        .doesNotContainIgnoringCase("secret_detail");
  }
}
