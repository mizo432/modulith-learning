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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneCriterion;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done 定義API（POST /api/v1/scrum-teams/{scrumTeamId}/definition-of-done）のテスト（UC-QL-001）。
 *
 * <p>例外の変換は QualityVerificationExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で、メッセージID（messageId）を含み、スタックトレースを含まずに返ることを確かめる
 * （docs/plans/issue-1033-plan.md D10）。項目単位の入力（必須・最大文字数）はリクエストで検証し、サービスを呼ばない。最大文字数は
 * DefinitionOfDone の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("DefinitionOfDoneCommandControllerのテスト（UC-QL-001 Definition of Doneを定義する）")
class DefinitionOfDoneCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId DOD_ID = SnowflakeId.of(9101L);
  private static final String TITLE = "チームAの完成の定義";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 19, 10, 30);
  private static final String INVALID_INPUT_ID = "w.ag.ql.2001";
  private static final String PERMISSION_DENIED_ID = "w.ag.ql.2002";
  private static final String ALREADY_DEFINED_ID = "w.ag.ql.2003";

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
    tokens.add(quoted("コードレビュー済み"));
    tokens.add(quoted("単体テスト合格"));
    tokens.add(quoted("ドキュメント更新済み"));
    return tokens;
  }

  /** 正しい本文の項目（値は JSON のトークン）。テストごとに項目を差し替え・削除して使う。 */
  private static Map<String, String> validFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("actorEmployeeId", quoted(String.valueOf(ACTOR_ID.value())));
    fields.put("title", quoted(TITLE));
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
    return post(String.valueOf(SCRUM_TEAM_ID.value()), body);
  }

  /** RFC 9457 の形で、指定したメッセージID を含み、スタックトレースを含まないことを確かめる（spec1033-task.md、D10）。 */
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

  private static DefinitionOfDone definedDefinition() {
    return DefinitionOfDone.define(
        DOD_ID,
        SCRUM_TEAM_ID,
        TITLE,
        List.of(
            DefinitionOfDoneCriterion.define(SnowflakeId.of(9201L), "コードレビュー済み"),
            DefinitionOfDoneCriterion.define(SnowflakeId.of(9202L), "単体テスト合格"),
            DefinitionOfDoneCriterion.define(SnowflakeId.of(9203L), "ドキュメント更新済み")),
        ACTOR_ID,
        CREATED_AT);
  }

  private void givenDefined() {
    when(defineDefinitionOfDoneCommandService.execute(any())).thenReturn(definedDefinition());
  }

  private DefineDefinitionOfDoneCommand executedCommand() {
    ArgumentCaptor<DefineDefinitionOfDoneCommand> captor =
        ArgumentCaptor.forClass(DefineDefinitionOfDoneCommand.class);
    verify(defineDefinitionOfDoneCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("定義できる場合（基本フロー3〜5）")
  class Success {

    @Test
    @DisplayName("定義したとき、201で登録したDoDを返す（IDは文字列、完成基準の項目は入力の順）")
    void shouldReturnCreatedDefinition() throws Exception {
      givenDefined();

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
      assertThat(JsonPath.<Object>read(json, "$.scrumTeamId")).isEqualTo("2001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
      assertThat(JsonPath.<Object>read(json, "$.title")).isEqualTo(TITLE);
      assertThat(JsonPath.<List<String>>read(json, "$.criteria"))
          .containsExactly("コードレビュー済み", "単体テスト合格", "ドキュメント更新済み");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-19T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-19T10:30:00");
    }

    @Test
    @DisplayName("定義したとき、パスのスクラムチームIDと本文の操作者・タイトル・完成基準の項目（入力の順）をコマンドへ渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenDefined();

      post(validBody());

      DefineDefinitionOfDoneCommand command = executedCommand();
      assertThat(command.scrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.title()).isEqualTo(TITLE);
      assertThat(command.criteria())
          .containsExactly("コードレビュー済み", "単体テスト合格", "ドキュメント更新済み");
      verifyNoInteractions(updateDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("項目・タイトルが最大文字数ちょうどのとき、201で定義でき、値は切り詰められずにコマンドへ渡る（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      givenDefined();
      String content = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH);
      String title = "い".repeat(DefinitionOfDone.TITLE_MAX_LENGTH);
      Map<String, String> fields = validFields();
      fields.put("title", quoted(title));
      fields.put("criteria", array(List.of(quoted(content))));

      MvcResult result = post(json(fields));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      DefineDefinitionOfDoneCommand command = executedCommand();
      assertThat(command.title()).isEqualTo(title);
      assertThat(command.criteria()).containsExactly(content);
    }
  }

  @Nested
  @DisplayName("完成基準の項目の未入力・空白・文字数超過（UC 制約1・2、代替フロー3a）は400で、サービスを呼ばない")
  class Criteria {

    private void assertRejected(MvcResult result) throws Exception {
      assertProblem(result, 400, INVALID_INPUT_ID);
      assertThat(detail(result)).contains("criteria");
    }

    @Test
    @DisplayName("完成基準の項目を省略・null・空配列にしたとき、400でcriteriaを返す")
    void shouldRejectMissingCriteria() throws Exception {
      assertRejected(post(bodyWith("criteria", null)));
      assertRejected(post(bodyWith("criteria", "null")));
      assertRejected(post(bodyWith("criteria", "[]")));
      verifyNoInteractions(defineDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("項目にnull・空文字・空白だけのものを含むとき、400でcriteriaを返す")
    void shouldRejectBlankCriterion() throws Exception {
      assertRejected(post(bodyWithSecondCriterion("null")));
      assertRejected(post(bodyWithSecondCriterion(quoted(""))));
      assertRejected(post(bodyWithSecondCriterion(quoted("   "))));
      verifyNoInteractions(defineDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）を1文字超えるとき、400でcriteriaを返す")
    void shouldRejectTooLongCriterion() throws Exception {
      assertRejected(
          post(
              bodyWithSecondCriterion(
                  quoted("あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH + 1)))));
      verifyNoInteractions(defineDefinitionOfDoneCommandService);
    }
  }

  @Nested
  @DisplayName("タイトル・操作者・IDの不正は400で、サービスを呼ばない")
  class OtherInputs {

    @Test
    @DisplayName("タイトルを省略・空文字・空白・最大文字数（TITLE_MAX_LENGTH）+1にしたとき、400でtitleを返す（INF-QL-01 title 必須、M7）")
    void shouldRejectInvalidTitle() throws Exception {
      List<MvcResult> results =
          List.of(
              post(bodyWith("title", null)),
              post(bodyWith("title", quoted(""))),
              post(bodyWith("title", quoted("  "))),
              post(bodyWith("title", quoted("い".repeat(DefinitionOfDone.TITLE_MAX_LENGTH + 1)))));

      for (MvcResult result : results) {
        assertProblem(result, 400, INVALID_INPUT_ID);
        assertThat(detail(result)).contains("title");
      }
      verifyNoInteractions(defineDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("操作者IDを省略・空白・数値でない値にしたとき、400となる")
    void shouldRejectInvalidActor() throws Exception {
      assertProblem(post(bodyWith("actorEmployeeId", null)), 400, INVALID_INPUT_ID);
      assertProblem(post(bodyWith("actorEmployeeId", quoted(" "))), 400, INVALID_INPUT_ID);
      assertProblem(post(bodyWith("actorEmployeeId", quoted("abc"))), 400, INVALID_INPUT_ID);
      verifyNoInteractions(defineDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("パスのスクラムチームIDが数値でないとき、400となる（ID形式不正）")
    void shouldRejectNonNumericTeamId() throws Exception {
      assertProblem(post("abc", validBody()), 400, INVALID_INPUT_ID);
      verifyNoInteractions(defineDefinitionOfDoneCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      assertProblem(post("{\"criteria\":"), 400, INVALID_INPUT_ID);
      verifyNoInteractions(defineDefinitionOfDoneCommandService);
    }
  }

  @Nested
  @DisplayName("サービスの例外をRFC 9457のエラー応答に変換する")
  class ServiceErrors {

    @Test
    @DisplayName("操作者がSMでも開発者でもないとき、403で権限なしのメッセージIDを返す（ACT-03・ACT-04）")
    void shouldReturnForbidden() throws Exception {
      when(defineDefinitionOfDoneCommandService.execute(any()))
          .thenThrow(
              new QualityVerificationPermissionDeniedException(
                  "Only the scrum master or developers of the team can define the definition of done"));

      assertProblem(post(validBody()), 403, PERMISSION_DENIED_ID);
    }

    @Test
    @DisplayName("チームにDoDが定義済みのとき、409で定義済みのメッセージIDを返す（D1）")
    void shouldReturnConflictWhenAlreadyDefined() throws Exception {
      when(defineDefinitionOfDoneCommandService.execute(any()))
          .thenThrow(
              new DefinitionOfDoneAlreadyDefinedException(
                  "Definition of done already defined: team 2001", null));

      assertProblem(post(validBody()), 409, ALREADY_DEFINED_ID);
    }

    @Test
    @DisplayName("一意制約の違反が伝わったとき、409で定義済みのメッセージIDを返し、DBのメッセージを応答に含めない（D6）")
    void shouldReturnConflictWithoutDbMessage() throws Exception {
      when(defineDefinitionOfDoneCommandService.execute(any()))
          .thenThrow(
              new DataIntegrityViolationException(
                  "duplicate key value violates unique constraint uk_secret_detail"));

      MvcResult result = post(validBody());

      assertProblem(result, 409, ALREADY_DEFINED_ID);
      assertThat(result.getResponse().getContentAsString())
          .doesNotContainIgnoringCase("duplicate key")
          .doesNotContainIgnoringCase("uk_secret_detail");
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき、400で入力不正のメッセージIDと拒否の理由を返す")
    void shouldReturnBadRequestOnDomainRejection() throws Exception {
      String reason = "Definition of done criteria must not be blank";
      when(defineDefinitionOfDoneCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException(reason));

      MvcResult result = post(validBody());

      assertProblem(result, 400, INVALID_INPUT_ID);
      assertThat(detail(result)).contains(reason);
    }
  }
}
