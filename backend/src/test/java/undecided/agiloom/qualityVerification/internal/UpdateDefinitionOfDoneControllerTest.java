package undecided.agiloom.qualityVerification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneCriterion;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done 更新API（PUT /api/v1/scrum-teams/{scrumTeamId}/definition-of-done）のテスト（UC-QL-002）。
 *
 * <p>例外の変換は QualityVerificationExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で、メッセージID（messageId）を含み、スタックトレースを含まずに返ることを確かめる
 * （docs/plans/issue-1034-plan.md D1・D5・D6）。項目単位の入力（必須・最大文字数）はリクエストで検証し、サービスを呼ばない。最大文字数は
 * DefinitionOfDone の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("DefinitionOfDoneCommandControllerの更新APIのテスト（UC-QL-002 Definition of Doneを更新する）")
class UpdateDefinitionOfDoneControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId DEFINED_BY = SnowflakeId.of(8002L);
  private static final SnowflakeId DOD_ID = SnowflakeId.of(9101L);
  private static final String TITLE = "チームAの完成の定義";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 20, 15, 45, 30);
  private static final String INVALID_INPUT_ID = "w.ag.ql.2001";
  private static final String PERMISSION_DENIED_ID = "w.ag.ql.2002";
  private static final String NOT_FOUND_ID = "w.ag.ql.2004";
  private static final String CONCURRENTLY_UPDATED_ID = "w.ag.ql.2005";

  @Mock private DefineDefinitionOfDoneCommandService defineDefinitionOfDoneCommandService;
  @Mock private UpdateDefinitionOfDoneCommandService updateDefinitionOfDoneCommandService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new DefinitionOfDoneCommandController(
                    defineDefinitionOfDoneCommandService, updateDefinitionOfDoneCommandService))
            .setControllerAdvice(new QualityVerificationExceptionHandler())
            .build();
  }

  /** JSON の文字列値として引用符で囲む。 */
  private static String quoted(String value) {
    return "\"" + value + "\"";
  }

  private static String json(Map<String, String> fields) {
    return fields.entrySet().stream()
        .map(e -> quoted(e.getKey()) + ":" + e.getValue())
        .collect(Collectors.joining(",", "{", "}"));
  }

  /** 完成基準の項目の配列（値は JSON のトークン）。 */
  private static String array(List<String> tokens) {
    return String.join(",", tokens).transform(joined -> "[" + joined + "]");
  }

  private static List<String> validCriteriaTokens() {
    List<String> tokens = new ArrayList<>();
    tokens.add(quoted("結合テスト合格"));
    tokens.add(quoted("コードレビュー済み"));
    tokens.add(quoted("リリースノート更新済み"));
    return tokens;
  }

  /** 正しい本文の項目（値は JSON のトークン）。テストごとに項目を差し替え・削除して使う。 */
  private static Map<String, String> validFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("actorEmployeeId", quoted(String.valueOf(ACTOR_ID.value())));
    fields.put("criteria", array(validCriteriaTokens()));
    return fields;
  }

  /** 本文の 1 つの項目を差し替えた本文。token が null ならその項目を本文に含めない。 */
  private static String bodyWith(String field, @Nullable String token) {
    Map<String, String> fields = validFields();
    if (token == null) {
      fields.remove(field);
    } else {
      fields.put(field, token);
    }
    return json(fields);
  }

  /** 2 件目の完成基準の項目を差し替えた本文。 */
  private static String bodyWithSecondCriterion(String token) {
    List<String> tokens = validCriteriaTokens();
    tokens.set(1, token);
    return bodyWith("criteria", array(tokens));
  }

  private static String validBody() {
    return json(validFields());
  }

  private MvcResult put(String scrumTeamId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/scrum-teams/" + scrumTeamId + "/definition-of-done")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String body) throws Exception {
    return put(String.valueOf(SCRUM_TEAM_ID.value()), body);
  }

  /** RFC 9457 の形で、指定したメッセージID を含み、スタックトレースを含まないことを確かめる。 */
  private static void assertProblem(MvcResult result, int status, String messageId)
      throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    String body = result.getResponse().getContentAsString();
    Map<String, Object> problem = JsonPath.read(body, "$");
    assertThat(problem).containsKeys("title", "status", "detail");
    assertThat(problem).doesNotContainKeys("trace", "stackTrace", "exception");
    assertThat(problem.get("status")).isEqualTo(status);
    assertThat(problem.get("messageId")).isEqualTo(messageId);
    assertThat(body).doesNotContain("at undecided.").doesNotContain("Exception:");
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  /** 定義済みの DoD を更新した後の集約（項目は更新後の 3 件、更新日時は UPDATED_AT）。 */
  private static DefinitionOfDone updatedDefinition() {
    DefinitionOfDone definition =
        DefinitionOfDone.define(
            DOD_ID,
            SCRUM_TEAM_ID,
            TITLE,
            List.of(DefinitionOfDoneCriterion.define(SnowflakeId.of(9201L), "コードレビュー済み")),
            DEFINED_BY,
            CREATED_AT);
    definition.updateCriteria(
        List.of(
            DefinitionOfDoneCriterion.define(SnowflakeId.of(9301L), "結合テスト合格"),
            DefinitionOfDoneCriterion.define(SnowflakeId.of(9302L), "コードレビュー済み"),
            DefinitionOfDoneCriterion.define(SnowflakeId.of(9303L), "リリースノート更新済み")),
        UPDATED_AT);
    return definition;
  }

  private void givenUpdated() {
    when(updateDefinitionOfDoneCommandService.execute(any())).thenReturn(updatedDefinition());
  }

  private UpdateDefinitionOfDoneCommand executedCommand() {
    ArgumentCaptor<UpdateDefinitionOfDoneCommand> captor =
        ArgumentCaptor.forClass(UpdateDefinitionOfDoneCommand.class);
    verify(updateDefinitionOfDoneCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("更新できる場合（基本フロー4〜6）")
  class Success {

    @Test
    @DisplayName("更新したとき、200で更新後のDoDを返す（IDは文字列、完成基準の項目は入力の順、定義者・定義日時・更新日時を含む、D1）")
    void shouldReturnUpdatedDefinition() throws Exception {
      givenUpdated();

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
      assertThat(JsonPath.<Object>read(json, "$.scrumTeamId")).isEqualTo("2001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8002");
      assertThat(JsonPath.<Object>read(json, "$.title")).isEqualTo(TITLE);
      assertThat(JsonPath.<List<String>>read(json, "$.criteria"))
          .containsExactly("結合テスト合格", "コードレビュー済み", "リリースノート更新済み");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-01T09:00:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-20T15:45:30");
    }

    @Test
    @DisplayName("更新したとき、パスのスクラムチームIDと本文の操作者・完成基準の項目（入力の順）をコマンドへ渡し、定義APIのサービスは呼ばない")
    void shouldPassRequestToCommand() throws Exception {
      givenUpdated();

      put(validBody());

      UpdateDefinitionOfDoneCommand command = executedCommand();
      assertThat(command.scrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.criteria())
          .containsExactly("結合テスト合格", "コードレビュー済み", "リリースノート更新済み");
      verifyNoInteractions(defineDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("項目が最大文字数ちょうどのとき、200で更新でき、値は切り詰められずにコマンドへ渡る（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      givenUpdated();
      String content = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH);

      MvcResult result = put(bodyWith("criteria", array(List.of(quoted(content)))));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().criteria()).containsExactly(content);
    }
  }

  @Nested
  @DisplayName("完成基準の項目の未入力・空白・文字数超過（UC 制約1・2、代替フロー4a）は400で、サービスを呼ばない")
  class Criteria {

    private void assertRejected(MvcResult result) throws Exception {
      assertProblem(result, 400, INVALID_INPUT_ID);
      assertThat(detail(result)).contains("criteria");
    }

    @Test
    @DisplayName("完成基準の項目を省略・null・空配列にしたとき、400でcriteriaを返す")
    void shouldRejectMissingCriteria() throws Exception {
      assertRejected(put(bodyWith("criteria", null)));
      assertRejected(put(bodyWith("criteria", "null")));
      assertRejected(put(bodyWith("criteria", "[]")));
      verifyNoInteractions(updateDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("項目にnull・空文字・空白だけのものを含むとき、400でcriteriaを返す")
    void shouldRejectBlankCriterion() throws Exception {
      assertRejected(put(bodyWithSecondCriterion("null")));
      assertRejected(put(bodyWithSecondCriterion(quoted(""))));
      assertRejected(put(bodyWithSecondCriterion(quoted("   "))));
      verifyNoInteractions(updateDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）を1文字超えるとき、400でcriteriaを返す")
    void shouldRejectTooLongCriterion() throws Exception {
      assertRejected(
          put(
              bodyWithSecondCriterion(
                  quoted("あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH + 1)))));
      verifyNoInteractions(updateDefinitionOfDoneCommandService);
    }
  }

  @Nested
  @DisplayName("操作者・IDの不正は400で、サービスを呼ばない")
  class OtherInputs {

    @Test
    @DisplayName("操作者IDを省略・空白・数値でない値にしたとき、400となる")
    void shouldRejectInvalidActor() throws Exception {
      assertProblem(put(bodyWith("actorEmployeeId", null)), 400, INVALID_INPUT_ID);
      assertProblem(put(bodyWith("actorEmployeeId", quoted(" "))), 400, INVALID_INPUT_ID);
      assertProblem(put(bodyWith("actorEmployeeId", quoted("abc"))), 400, INVALID_INPUT_ID);
      verifyNoInteractions(updateDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("パスのスクラムチームIDが数値でないとき、400となる（ID形式不正）")
    void shouldRejectNonNumericTeamId() throws Exception {
      assertProblem(put("abc", validBody()), 400, INVALID_INPUT_ID);
      verifyNoInteractions(updateDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      assertProblem(put("{\"criteria\":"), 400, INVALID_INPUT_ID);
      verifyNoInteractions(updateDefinitionOfDoneCommandService);
    }
  }

  @Nested
  @DisplayName("サービスの例外をRFC 9457のエラー応答に変換する")
  class ServiceErrors {

    @Test
    @DisplayName("操作者がSMでも開発者でもないとき、403で権限なしのメッセージIDを返す（ACT-03・ACT-04）")
    void shouldReturnForbidden() throws Exception {
      when(updateDefinitionOfDoneCommandService.execute(any()))
          .thenThrow(
              new QualityVerificationPermissionDeniedException(
                  "Only the scrum master or developers of the team can update the definition of done"));

      assertProblem(put(validBody()), 403, PERMISSION_DENIED_ID);
    }

    @Test
    @DisplayName("チームにDoDが定義されていないとき、404で対象なしのメッセージIDを返す（前置条件2、D6）")
    void shouldReturnNotFound() throws Exception {
      when(updateDefinitionOfDoneCommandService.execute(any()))
          .thenThrow(
              new DefinitionOfDoneNotFoundException("Definition of done not found: team 2001"));

      assertProblem(put(validBody()), 404, NOT_FOUND_ID);
    }

    @Test
    @DisplayName("楽観ロックの競合が伝わったとき、409で同時更新のメッセージIDを返し（定義済みの2003にしない）、例外のメッセージを応答に含めない（D5）")
    void shouldReturnConflictOnOptimisticLockFailure() throws Exception {
      when(updateDefinitionOfDoneCommandService.execute(any()))
          .thenThrow(
              new OptimisticLockingFailureException(
                  "Row was updated or deleted by another transaction: secret_detail"));

      MvcResult result = put(validBody());

      assertProblem(result, 409, CONCURRENTLY_UPDATED_ID);
      assertThat(result.getResponse().getContentAsString())
          .doesNotContainIgnoringCase("another transaction")
          .doesNotContainIgnoringCase("secret_detail");
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき、400で入力不正のメッセージIDと拒否の理由を返す")
    void shouldReturnBadRequestOnDomainRejection() throws Exception {
      String reason = "Definition of done requires at least one criterion";
      when(updateDefinitionOfDoneCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException(reason));

      MvcResult result = put(validBody());

      assertProblem(result, 400, INVALID_INPUT_ID);
      assertThat(detail(result)).contains(reason);
    }
  }
}
