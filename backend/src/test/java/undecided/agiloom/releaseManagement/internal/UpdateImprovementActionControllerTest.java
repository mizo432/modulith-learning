package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション更新API（PUT /api/v1/retrospectives/{retrospectiveId}/improvement-actions/{improvementActionId}）のテスト
 * （UC-AD-020）。
 *
 * <p>本文は {@code actorEmployeeId・progress・status}。進捗は必須（制約1、代替フロー4a）で、状態はコード値で受け取る（ADR-003）。
 * 例外の変換は既存の ReleasePlanExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。最大文字数は ImprovementAction の定数を基準に組み立て、数値を直書きしない
 * （ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ImprovementActionCommandControllerのテスト（UC-AD-020 改善アクションを更新する）")
class UpdateImprovementActionControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId ACTION_CREATED_BY = SnowflakeId.of(8004L);
  private static final SnowflakeId IMPROVEMENT_ACTION_ID = SnowflakeId.of(9701L);

  private static final String NAME = "レビュー担当の輪番制";
  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 20, 9, 0);

  private static final String PROGRESS = "初週は3日だけ輪番が回った";
  private static final ImprovementActionStatus STATUS = ImprovementActionStatus.IN_PROGRESS;

  @Mock private RecordImprovementActionCommandService recordImprovementActionCommandService;
  @Mock private UpdateImprovementActionCommandService updateImprovementActionCommandService;
  @Mock private ImprovementActionQueryService improvementActionQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new ImprovementActionCommandController(
                    recordImprovementActionCommandService,
                    updateImprovementActionCommandService,
                    improvementActionQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** JSON の文字列値として引用符で囲む。 */
  private static String quoted(String value) {
    return "\"" + value + "\"";
  }

  /** 正しい本文の項目（値は JSON のトークン）。テストごとに項目を差し替え・削除して使う。 */
  private static Map<String, String> validFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("actorEmployeeId", quoted(String.valueOf(ACTOR_ID.value())));
    fields.put("progress", quoted(PROGRESS));
    fields.put("status", quoted(STATUS.name()));
    return fields;
  }

  private static String json(Map<String, String> fields) {
    return fields.entrySet().stream()
        .map(e -> quoted(e.getKey()) + ":" + e.getValue())
        .collect(Collectors.joining(",", "{", "}"));
  }

  /** 1 つの項目を差し替えた本文。token が null ならその項目を本文に含めない。 */
  private static String bodyWith(String field, @Nullable String token) {
    Map<String, String> fields = validFields();
    if (token == null) {
      fields.remove(field);
    } else {
      fields.put(field, token);
    }
    return json(fields);
  }

  private static String validBody() {
    return json(validFields());
  }

  private MvcResult put(String retrospectiveId, String improvementActionId, String body)
      throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put(
                    "/api/v1/retrospectives/"
                        + retrospectiveId
                        + "/improvement-actions/"
                        + improvementActionId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String body) throws Exception {
    return put(
        String.valueOf(RETROSPECTIVE_ID.value()),
        String.valueOf(IMPROVEMENT_ACTION_ID.value()),
        body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  /** 更新後の改善アクション（サービスが保存し、参照サービスが読み直す想定の値）。 */
  private static ImprovementAction updatedAction(String progress, ImprovementActionStatus status) {
    ImprovementAction action =
        ImprovementAction.record(
            IMPROVEMENT_ACTION_ID,
            RETROSPECTIVE_ID,
            NAME,
            CONTENT,
            ASSIGNEE,
            DUE_DATE,
            ACTION_CREATED_BY,
            CREATED_AT);
    action.update(progress, status, UPDATED_AT);
    return action;
  }

  /** サービスが改善アクションを更新し、更新後の改善アクションを参照できる状態にする。 */
  private void givenUpdated(ImprovementAction action) {
    when(updateImprovementActionCommandService.execute(any())).thenReturn(IMPROVEMENT_ACTION_ID);
    when(improvementActionQueryService.findById(IMPROVEMENT_ACTION_ID))
        .thenReturn(Optional.of(action));
  }

  private UpdateImprovementActionCommand executedCommand() {
    ArgumentCaptor<UpdateImprovementActionCommand> captor =
        ArgumentCaptor.forClass(UpdateImprovementActionCommand.class);
    verify(updateImprovementActionCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("更新できる場合（基本フロー4〜6）")
  class Success {

    @Test
    @DisplayName("更新したとき、200で更新後の改善アクションを返す（IDは文字列、進捗・状態は新しい値、アクション名・内容・担当者・期限・作成者・作成日時は元のまま）")
    void shouldReturnUpdatedAction() throws Exception {
      givenUpdated(updatedAction(PROGRESS, STATUS));

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9701");
      assertThat(JsonPath.<Object>read(json, "$.retrospectiveId")).isEqualTo("9601");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8004");
      assertThat(JsonPath.<Object>read(json, "$.progress")).isEqualTo(PROGRESS);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("IN_PROGRESS");
      assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo(NAME);
      assertThat(JsonPath.<Object>read(json, "$.content")).isEqualTo(CONTENT);
      assertThat(JsonPath.<Object>read(json, "$.assignee")).isEqualTo(ASSIGNEE);
      assertThat(JsonPath.<Object>read(json, "$.dueDate")).isEqualTo("2027-01-15");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-15T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-20T09:00:00");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("更新したとき、パスのレトロスペクティブID・改善アクションIDと本文の操作者・進捗・状態をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenUpdated(updatedAction(PROGRESS, STATUS));

      put(validBody());

      UpdateImprovementActionCommand command = executedCommand();
      assertThat(command.retrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
      assertThat(command.improvementActionId()).isEqualTo(IMPROVEMENT_ACTION_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.progress()).isEqualTo(PROGRESS);
      assertThat(command.status()).isEqualTo(STATUS);
    }

    @Test
    @DisplayName("状態はコード値で受け取り、enum定数としてコマンドに渡す（ADR-003）")
    void shouldPassStatusCodeAsEnum() throws Exception {
      givenUpdated(updatedAction(PROGRESS, ImprovementActionStatus.NOT_STARTED));

      MvcResult result = put(bodyWith("status", quoted("NOT_STARTED")));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().status()).isEqualTo(ImprovementActionStatus.NOT_STARTED);
    }

    @Test
    @DisplayName("進捗が最大文字数ちょうどのとき、200で更新でき、そのままコマンドへ渡る（ADR-002）")
    void shouldAcceptMaxLengthProgress() throws Exception {
      String progress = "い".repeat(ImprovementAction.PROGRESS_MAX_LENGTH);
      givenUpdated(updatedAction(progress, STATUS));

      MvcResult result = put(bodyWith("progress", quoted(progress)));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().progress()).isEqualTo(progress);
    }
  }

  @Nested
  @DisplayName("必須項目の未入力・空白（代替フロー4a、UC 制約1）は400で項目名を返し、サービスを呼ばない")
  class RequiredFields {

    @Test
    @DisplayName("進捗を省略・空・空白・nullにしたとき、400でprogressを返す（制約1）")
    void shouldRejectMissingProgress() throws Exception {
      MvcResult missing = put(bodyWith("progress", null));
      MvcResult empty = put(bodyWith("progress", quoted("")));
      MvcResult blank = put(bodyWith("progress", quoted("  ")));
      MvcResult explicitNull = put(bodyWith("progress", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("progress");
      assertProblem(empty, 400);
      assertThat(detail(empty)).contains("progress");
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains("progress");
      assertProblem(explicitNull, 400);
      assertThat(detail(explicitNull)).contains("progress");
      verifyNoInteractions(updateImprovementActionCommandService);
    }

    @Test
    @DisplayName("状態を省略・nullにしたとき、400でstatusを返す（INF-AD-09 状態 必須）")
    void shouldRejectMissingStatus() throws Exception {
      MvcResult missing = put(bodyWith("status", null));
      MvcResult explicitNull = put(bodyWith("status", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("status");
      assertProblem(explicitNull, 400);
      assertThat(detail(explicitNull)).contains("status");
      verifyNoInteractions(updateImprovementActionCommandService);
    }

    @Test
    @DisplayName("操作者IDを省略・空白にしたとき、400となる")
    void shouldRejectMissingActor() throws Exception {
      MvcResult missing = put(bodyWith("actorEmployeeId", null));
      MvcResult blank = put(bodyWith("actorEmployeeId", quoted(" ")));

      assertProblem(missing, 400);
      assertProblem(blank, 400);
      verifyNoInteractions(updateImprovementActionCommandService);
    }
  }

  @Nested
  @DisplayName("最大文字数・コード値・ID（ADR-002、ADR-003）は400で、サービスを呼ばない")
  class OtherBadRequest {

    @Test
    @DisplayName("進捗が最大文字数を1文字超えるとき、400でprogressを返す（ADR-002）")
    void shouldRejectTooLongProgress() throws Exception {
      MvcResult result =
          put(
              bodyWith(
                  "progress", quoted("い".repeat(ImprovementAction.PROGRESS_MAX_LENGTH + 1))));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("progress");
      verifyNoInteractions(updateImprovementActionCommandService);
    }

    @Test
    @DisplayName("状態が定義にないコード値・日本語ラベルのとき、400となる（ADR-003）")
    void shouldRejectUnknownStatus() throws Exception {
      MvcResult unknown = put(bodyWith("status", quoted("DONE")));
      MvcResult label = put(bodyWith("status", quoted(ImprovementActionStatus.COMPLETED.label())));

      assertProblem(unknown, 400);
      assertProblem(label, 400);
      verifyNoInteractions(updateImprovementActionCommandService);
    }

    @Test
    @DisplayName("レトロスペクティブIDが数値でないとき、400となる")
    void shouldRejectNonNumericRetrospectiveId() throws Exception {
      MvcResult result =
          put("abc", String.valueOf(IMPROVEMENT_ACTION_ID.value()), validBody());

      assertProblem(result, 400);
      verifyNoInteractions(updateImprovementActionCommandService);
    }

    @Test
    @DisplayName("改善アクションIDが数値でないとき、400となる")
    void shouldRejectNonNumericImprovementActionId() throws Exception {
      MvcResult result = put(String.valueOf(RETROSPECTIVE_ID.value()), "xyz", validBody());

      assertProblem(result, 400);
      verifyNoInteractions(updateImprovementActionCommandService);
    }

    @Test
    @DisplayName("操作者IDが数値でないとき、400となる")
    void shouldRejectNonNumericActorId() throws Exception {
      MvcResult result = put(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(result, 400);
      verifyNoInteractions(updateImprovementActionCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = put("{\"progress\":");

      assertProblem(result, 400);
      verifyNoInteractions(updateImprovementActionCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("レトロスペクティブ・スプリント・改善アクションが存在しないとき、404となる（前置条件）")
    void shouldReturnNotFound() throws Exception {
      when(updateImprovementActionCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Improvement action not found: 9701"));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者がSMでも開発者でもないとき、403となる（BUC-AD-08 制約2）")
    void shouldReturnForbidden() throws Exception {
      when(updateImprovementActionCommandService.execute(any()))
          .thenThrow(
              new ReleasePlanPermissionDeniedException(
                  "Only the scrum master or a developer of the product can update an improvement"
                      + " action"));

      MvcResult result = put(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("終端状態・状態遷移ルール違反・同時の更新（IllegalStateException）は409となり、サービスのメッセージをdetailに返す")
    void shouldReturnConflict() throws Exception {
      String message = "Improvement action cannot change status from NOT_STARTED to COMPLETED";
      when(updateImprovementActionCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400となる")
    void shouldReturnBadRequestForDomainRejection() throws Exception {
      when(updateImprovementActionCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Progress is required"));

      MvcResult result = put(validBody());

      assertProblem(result, 400);
    }
  }
}
