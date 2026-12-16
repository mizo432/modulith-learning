package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準定義 API の業務エラーのログのテスト（UC-PR-001、spec1016-task.md「業務エラーはメッセージID付きで WARN」）。
 *
 * <p>PriorityDecisionExceptionHandler が 400・403・409 に変換するすべての分岐で、ハンドラの logger に WARN のイベントが 1 件だけ
 * 記録され、そのメッセージにメッセージID（log-messages.properties に登録した ID）が含まれることを確かめる。ID が未登録のときに
 * LogIdBasedLogger が出す {@code UNDEFINED-MESSAGE} を含まないことも確かめ、ID の登録漏れを検出する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("PriorityDecisionExceptionHandlerの業務エラーのWARNログのテスト（UC-PR-001）")
class PriorityDecisionExceptionHandlerLoggingTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9101L);
  private static final String INVALID_INPUT_ID = "w.ag.pr.2001";
  private static final String PERMISSION_DENIED_ID = "w.ag.pr.2002";
  private static final String ALREADY_DEFINED_ID = "w.ag.pr.2003";
  private static final String VALID_BODY =
      "{\"actorEmployeeId\":\"8001\",\"items\":["
          + "{\"category\":\"VALUE\",\"name\":\"顧客価値\",\"weight\":40},"
          + "{\"category\":\"KANO\",\"name\":\"Kano分類\",\"weight\":20},"
          + "{\"category\":\"RISK\",\"name\":\"技術リスク\",\"weight\":25},"
          + "{\"category\":\"COST\",\"name\":\"開発コスト\",\"weight\":15}]}";

  @Mock private DefineEvaluationCriteriaCommandService defineEvaluationCriteriaCommandService;
  @Mock private EvaluationCriteriaQueryService evaluationCriteriaQueryService;

  private MockMvc mockMvc;
  private Logger logger;
  private ListAppender<ILoggingEvent> appender;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new EvaluationCriteriaCommandController(
                    defineEvaluationCriteriaCommandService, evaluationCriteriaQueryService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
    logger = (Logger) LoggerFactory.getLogger(PriorityDecisionExceptionHandler.class);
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

  private MvcResult post(String productId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/products/" + productId + "/evaluation-criteria")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(String body) throws Exception {
    return post(String.valueOf(PRODUCT_ID.value()), body);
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
  @DisplayName("リクエストの検証エラー（評価項目なし）で400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnValidationError() throws Exception {
    MvcResult result = post("{\"actorEmployeeId\":\"8001\",\"items\":[]}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains("items");
  }

  @Test
  @DisplayName("本文がJSONとして読めず400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnMalformedBody() throws Exception {
    MvcResult result = post("{\"items\":");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("ドメインが入力を拒否して400を返すとき、入力不正のメッセージIDと拒否の理由を含むWARNを1件記録する")
  void shouldWarnOnDomainRejection() throws Exception {
    String reason = "Evaluation items must include categories: [COST]";
    when(defineEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException(reason));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains(reason);
  }

  @Test
  @DisplayName("プロダクトIDが数値でなく400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnNonNumericId() throws Exception {
    MvcResult result = post("abc", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("操作者がPOでなく403を返すとき、権限なしのメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnPermissionDenied() throws Exception {
    when(defineEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(
            new PriorityDecisionPermissionDeniedException(
                "Only the product owner of the product can define evaluation criteria: product 1001"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertSingleWarnWithId(PERMISSION_DENIED_ID);
  }

  @Test
  @DisplayName("評価基準が定義済みで409を返すとき、定義済みのメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnAlreadyDefined() throws Exception {
    when(defineEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Evaluation criteria already defined: product 1001"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertSingleWarnWithId(ALREADY_DEFINED_ID);
  }

  @Test
  @DisplayName("一意制約の違反が伝わり409を返すとき、定義済みのメッセージIDを含むWARNを1件記録し、DBのメッセージをログに含めない")
  void shouldWarnOnDataIntegrityViolationWithoutDbMessage() throws Exception {
    when(defineEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(
            new DataIntegrityViolationException(
                "duplicate key value violates unique constraint uk_secret_detail"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(ALREADY_DEFINED_ID))
        .doesNotContainIgnoringCase("duplicate key")
        .doesNotContainIgnoringCase("uk_secret_detail");
  }

  @Test
  @DisplayName("定義に成功して201を返すとき、ハンドラはログを記録しない")
  void shouldNotLogOnSuccess() throws Exception {
    when(defineEvaluationCriteriaCommandService.execute(any())).thenReturn(CRITERIA_ID);
    when(evaluationCriteriaQueryService.findById(CRITERIA_ID))
        .thenReturn(Optional.of(definedCriteria()));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(appender.list).isEmpty();
  }

  private static EvaluationCriteria definedCriteria() {
    return EvaluationCriteria.define(
        CRITERIA_ID,
        PRODUCT_ID,
        List.of(
            EvaluationCriterionItem.define(
                SnowflakeId.of(9201L), EvaluationCategory.VALUE, "顧客価値", new BigDecimal("40")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9202L), EvaluationCategory.KANO, "Kano分類", new BigDecimal("20")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9203L), EvaluationCategory.RISK, "技術リスク", new BigDecimal("25")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9204L), EvaluationCategory.COST, "開発コスト", new BigDecimal("15"))),
        null,
        ACTOR_ID,
        LocalDateTime.of(2026, 12, 16, 10, 30));
  }
}
