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
import java.util.Optional;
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
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション記録APIのテスト（UC-AD-019）。
 *
 * <p>入口は {@code POST /api/v1/retrospectives/{retrospectiveId}/improvement-actions}（1 つのレトロスペクティブに複数の改善アクション
 * が付くため複数形、docs/plans/issue-792-plan.md R3）。本文は {@code actorEmployeeId・name・content・assignee・dueDate}。例外の変換は
 * 既存の ReleasePlanExceptionHandler が担う（assignableTypes に ImprovementActionCommandController を含める）ため、同じハンドラーを
 * standalone の MockMvc に設定し、RFC 9457（application/problem+json）で返ることを確かめる。最大文字数は ImprovementAction の定数を
 * 基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ImprovementActionCommandControllerのテスト（UC-AD-019 改善アクションを記録する）")
class ImprovementActionCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId IMPROVEMENT_ACTION_ID = SnowflakeId.of(9701L);

  private static final String NAME = "レビュー担当の輪番制";
  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final String DUE_DATE_TEXT = "2027-01-15";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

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

  /** 本文の各項目。null ならその項目を本文に含めない。 */
  private record Body(
      @Nullable String actorEmployeeId,
      @Nullable String name,
      @Nullable String content,
      @Nullable String assignee,
      @Nullable String dueDate) {

    String json() {
      StringBuilder json = new StringBuilder("{");
      appendText(json, "actorEmployeeId", actorEmployeeId);
      appendText(json, "name", name);
      appendText(json, "content", content);
      appendText(json, "assignee", assignee);
      appendText(json, "dueDate", dueDate);
      return json.append("}").toString();
    }

    private static void appendText(StringBuilder json, String field, @Nullable String value) {
      if (value == null) {
        return;
      }
      if (json.length() > 1) {
        json.append(",");
      }
      json.append("\"").append(field).append("\":\"").append(value).append("\"");
    }

    Body withActor(@Nullable String value) {
      return new Body(value, name, content, assignee, dueDate);
    }

    Body withName(@Nullable String value) {
      return new Body(actorEmployeeId, value, content, assignee, dueDate);
    }

    Body withContent(@Nullable String value) {
      return new Body(actorEmployeeId, name, value, assignee, dueDate);
    }

    Body withAssignee(@Nullable String value) {
      return new Body(actorEmployeeId, name, content, value, dueDate);
    }

    Body withDueDate(@Nullable String value) {
      return new Body(actorEmployeeId, name, content, assignee, value);
    }
  }

  private static Body validBody() {
    return new Body(String.valueOf(ACTOR_ID.value()), NAME, CONTENT, ASSIGNEE, DUE_DATE_TEXT);
  }

  private MvcResult post(String retrospectiveId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/retrospectives/" + retrospectiveId + "/improvement-actions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(Body body) throws Exception {
    return post(String.valueOf(RETROSPECTIVE_ID.value()), body.json());
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  private void givenRecorded(String name, String content, String assignee) {
    ImprovementAction action =
        ImprovementAction.record(
            IMPROVEMENT_ACTION_ID,
            RETROSPECTIVE_ID,
            name,
            content,
            assignee,
            DUE_DATE,
            ACTOR_ID,
            CREATED_AT);
    when(recordImprovementActionCommandService.execute(any())).thenReturn(IMPROVEMENT_ACTION_ID);
    when(improvementActionQueryService.findById(IMPROVEMENT_ACTION_ID))
        .thenReturn(Optional.of(action));
  }

  private void givenRecorded() {
    givenRecorded(NAME, CONTENT, ASSIGNEE);
  }

  private RecordImprovementActionCommand executedCommand() {
    ArgumentCaptor<RecordImprovementActionCommand> captor =
        ArgumentCaptor.forClass(RecordImprovementActionCommand.class);
    verify(recordImprovementActionCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("記録できる場合（基本フロー3〜5）")
  class Success {

    @Test
    @DisplayName("記録したとき、201で未着手の改善アクションを返す（IDは文字列、期限は日付）")
    void shouldReturnRecordedImprovementAction() throws Exception {
      givenRecorded();

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9701");
      assertThat(JsonPath.<Object>read(json, "$.retrospectiveId")).isEqualTo("9601");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8002");
      assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo(NAME);
      assertThat(JsonPath.<Object>read(json, "$.content")).isEqualTo(CONTENT);
      assertThat(JsonPath.<Object>read(json, "$.assignee")).isEqualTo(ASSIGNEE);
      assertThat(JsonPath.<Object>read(json, "$.dueDate")).isEqualTo(DUE_DATE_TEXT);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("NOT_STARTED");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-15T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-15T10:30:00");
      verifyNoInteractions(updateImprovementActionCommandService);
    }

    @Test
    @DisplayName("記録したとき、パスのレトロスペクティブIDと本文の内容をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenRecorded();

      post(validBody());

      RecordImprovementActionCommand command = executedCommand();
      assertThat(command.retrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.name()).isEqualTo(NAME);
      assertThat(command.content()).isEqualTo(CONTENT);
      assertThat(command.assignee()).isEqualTo(ASSIGNEE);
      assertThat(command.dueDate()).isEqualTo(DUE_DATE);
    }

    @Test
    @DisplayName("アクション名・内容・担当者が最大文字数ちょうどのとき、201で記録できる（UC 制約2、ADR-002）")
    void shouldAcceptBoundaryValues() throws Exception {
      String name = "あ".repeat(ImprovementAction.NAME_MAX_LENGTH);
      String content = "い".repeat(ImprovementAction.CONTENT_MAX_LENGTH);
      String assignee = "う".repeat(ImprovementAction.ASSIGNEE_MAX_LENGTH);
      givenRecorded(name, content, assignee);

      MvcResult result =
          post(validBody().withName(name).withContent(content).withAssignee(assignee));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      RecordImprovementActionCommand command = executedCommand();
      assertThat(command.name()).isEqualTo(name);
      assertThat(command.content()).isEqualTo(content);
      assertThat(command.assignee()).isEqualTo(assignee);
    }
  }

  @Nested
  @DisplayName("入力エラー（代替フロー3a、制約1・制約2、INF-AD-09 必須、数値でないID）")
  class InvalidInput {

    @Test
    @DisplayName("内容が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1、R1）")
    void shouldRejectMissingContent() throws Exception {
      MvcResult result = post(validBody().withContent(null));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("content");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("内容が空白だけのとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectBlankContent() throws Exception {
      MvcResult result = post(validBody().withContent("   "));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("content");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("内容が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約2）")
    void shouldRejectTooLongContent() throws Exception {
      String over = "い".repeat(ImprovementAction.CONTENT_MAX_LENGTH + 1);

      MvcResult result = post(validBody().withContent(over));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("content");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("担当者が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectMissingAssignee() throws Exception {
      MvcResult result = post(validBody().withAssignee(null));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("assignee");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("担当者が空白だけのとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectBlankAssignee() throws Exception {
      MvcResult result = post(validBody().withAssignee(" "));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("assignee");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("担当者が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（R5）")
    void shouldRejectTooLongAssignee() throws Exception {
      String over = "う".repeat(ImprovementAction.ASSIGNEE_MAX_LENGTH + 1);

      MvcResult result = post(validBody().withAssignee(over));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("assignee");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("アクション名が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（INF-AD-09 必須、R2）")
    void shouldRejectMissingName() throws Exception {
      MvcResult result = post(validBody().withName(null));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("アクション名が空白だけのとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（R2）")
    void shouldRejectBlankName() throws Exception {
      MvcResult result = post(validBody().withName("  "));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("アクション名が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（R2）")
    void shouldRejectTooLongName() throws Exception {
      String over = "あ".repeat(ImprovementAction.NAME_MAX_LENGTH + 1);

      MvcResult result = post(validBody().withName(over));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("期限が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（BUC-AD-08 制約1、R4）")
    void shouldRejectMissingDueDate() throws Exception {
      MvcResult result = post(validBody().withDueDate(null));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("dueDate");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("期限が日付として読めないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectMalformedDueDate() throws Exception {
      MvcResult result = post(validBody().withDueDate("2027-13-40"));

      assertProblem(result, 400);
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("操作者IDが無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result = post(validBody().withActor(null));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("actorEmployeeId");
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("操作者IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericActor() throws Exception {
      MvcResult result = post(validBody().withActor("abc"));

      assertProblem(result, 400);
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("レトロスペクティブIDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericRetrospectiveId() throws Exception {
      MvcResult result = post("abc", validBody().json());

      assertProblem(result, 400);
      verifyNoInteractions(recordImprovementActionCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post(String.valueOf(RETROSPECTIVE_ID.value()), "{\"name\":");

      assertProblem(result, 400);
      verifyNoInteractions(recordImprovementActionCommandService);
    }
  }

  @Nested
  @DisplayName("コマンドが拒否した場合")
  class Rejected {

    @Test
    @DisplayName("レトロスペクティブまたはそのスプリントが存在しないとき、404のProblem Detailsを返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      when(recordImprovementActionCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Retrospective not found: 9601"));

      MvcResult result = post(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者がSM・開発者でないとき、403のProblem Detailsを返す（ACT-03・ACT-04のみ、BUC-AD-08 制約2）")
    void shouldReturnForbidden() throws Exception {
      when(recordImprovementActionCommandService.execute(any()))
          .thenThrow(
              new ReleasePlanPermissionDeniedException(
                  "Only the scrum master or a developer of the product can record an improvement action"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("同じ改善アクションがすでにあるとき、409のProblem Detailsを返し、detailはサービスのメッセージになる（INF-AD-09 同一性）")
    void shouldReturnConflictOnDuplicate() throws Exception {
      String message = "Improvement action already exists: retrospective 9601";
      when(recordImprovementActionCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400のProblem Detailsを返す（代替フロー3a）")
    void shouldReturnBadRequestOnIllegalArgument() throws Exception {
      when(recordImprovementActionCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Content is required"));

      MvcResult result = post(validBody());

      assertProblem(result, 400);
    }
  }
}
