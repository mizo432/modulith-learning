package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Map;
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
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブ記録APIのテスト（UC-AD-017）。
 *
 * <p>入口は {@code POST /api/v1/sprints/{sprintId}/retrospective}（1 つのスプリントに 1 件のため単数形、
 * docs/plans/issue-790-plan.md）。本文の Try 項目は JSON では {@code try}、Java では {@code tryItem} とする。例外の変換は既存の
 * ReleasePlanExceptionHandler が担う（assignableTypes に RetrospectiveCommandController を含める）ため、同じハンドラーを
 * standalone の MockMvc に設定し、RFC 9457（application/problem+json）で返ることを確かめる。最大文字数・下限は Retrospective の
 * 定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RetrospectiveCommandControllerのテスト（UC-AD-017 レトロスペクティブを記録する）")
class RetrospectiveCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);

  private static final String HELD_AT_TEXT = "2026-12-14T15:00:00";
  private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 12, 14, 15, 0);
  private static final String KEEP = "デイリースクラムを15分以内に終えられた";
  private static final String PROBLEM = "レビュー待ちのプルリクエストが滞留した";
  private static final String TRY = "レビュー担当を毎朝決める";
  private static final int PARTICIPANT_COUNT = 6;
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  @Mock private RecordRetrospectiveCommandService recordRetrospectiveCommandService;
  @Mock private RetrospectiveQueryService retrospectiveQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new RetrospectiveCommandController(
                    recordRetrospectiveCommandService, retrospectiveQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** 本文の各項目。文字列項目は null ならその項目を本文に含めない。 */
  private record Body(
      @Nullable String actorEmployeeId,
      @Nullable String heldAt,
      @Nullable String keep,
      @Nullable String problem,
      @Nullable String tryItem,
      @Nullable Integer participantCount) {

    String json() {
      StringBuilder json = new StringBuilder("{");
      appendText(json, "actorEmployeeId", actorEmployeeId);
      appendText(json, "heldAt", heldAt);
      appendText(json, "keep", keep);
      appendText(json, "problem", problem);
      appendText(json, "try", tryItem);
      if (participantCount != null) {
        separate(json);
        json.append("\"participantCount\":").append(participantCount);
      }
      return json.append("}").toString();
    }

    private static void appendText(StringBuilder json, String field, @Nullable String value) {
      if (value == null) {
        return;
      }
      separate(json);
      json.append("\"").append(field).append("\":\"").append(value).append("\"");
    }

    private static void separate(StringBuilder json) {
      if (json.length() > 1) {
        json.append(",");
      }
    }

    Body withActor(@Nullable String value) {
      return new Body(value, heldAt, keep, problem, tryItem, participantCount);
    }

    Body withHeldAt(@Nullable String value) {
      return new Body(actorEmployeeId, value, keep, problem, tryItem, participantCount);
    }

    Body withItems(@Nullable String k, @Nullable String p, @Nullable String t) {
      return new Body(actorEmployeeId, heldAt, k, p, t, participantCount);
    }

    Body withParticipants(@Nullable Integer value) {
      return new Body(actorEmployeeId, heldAt, keep, problem, tryItem, value);
    }
  }

  private static Body validBody() {
    return new Body(
        String.valueOf(ACTOR_ID.value()), HELD_AT_TEXT, KEEP, PROBLEM, TRY, PARTICIPANT_COUNT);
  }

  private MvcResult post(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/retrospective")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(Body body) throws Exception {
    return post(String.valueOf(SPRINT_ID.value()), body.json());
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  private void givenRecorded(
      @Nullable String keep,
      @Nullable String problem,
      @Nullable String tryItem,
      @Nullable Integer participantCount) {
    Retrospective retrospective =
        Retrospective.record(
            RETROSPECTIVE_ID,
            SPRINT_ID,
            HELD_AT,
            keep,
            problem,
            tryItem,
            participantCount,
            ACTOR_ID,
            CREATED_AT);
    when(recordRetrospectiveCommandService.execute(any())).thenReturn(RETROSPECTIVE_ID);
    when(retrospectiveQueryService.findById(RETROSPECTIVE_ID))
        .thenReturn(Optional.of(retrospective));
  }

  private void givenRecorded() {
    givenRecorded(KEEP, PROBLEM, TRY, PARTICIPANT_COUNT);
  }

  private RecordRetrospectiveCommand executedCommand() {
    ArgumentCaptor<RecordRetrospectiveCommand> captor =
        ArgumentCaptor.forClass(RecordRetrospectiveCommand.class);
    verify(recordRetrospectiveCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("記録できる場合（基本フロー3〜5）")
  class Success {

    @Test
    @DisplayName("記録したとき、201で記録済のレトロスペクティブを返す（IDは文字列、Try項目はtry）")
    void shouldReturnRecordedRetrospective() throws Exception {
      givenRecorded();

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9601");
      assertThat(JsonPath.<Object>read(json, "$.sprintId")).isEqualTo("5001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8002");
      assertThat(JsonPath.<Object>read(json, "$.heldAt")).isEqualTo(HELD_AT_TEXT);
      assertThat(JsonPath.<Object>read(json, "$.keep")).isEqualTo(KEEP);
      assertThat(JsonPath.<Object>read(json, "$.problem")).isEqualTo(PROBLEM);
      assertThat(JsonPath.<Object>read(json, "$.try")).isEqualTo(TRY);
      assertThat(JsonPath.<Object>read(json, "$.participantCount")).isEqualTo(PARTICIPANT_COUNT);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("RECORDED");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-15T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-15T10:30:00");
    }

    @Test
    @DisplayName("記録したとき、パスのスプリントIDと本文の内容（tryはTry項目）をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenRecorded();

      post(validBody());

      RecordRetrospectiveCommand command = executedCommand();
      assertThat(command.sprintId()).isEqualTo(SPRINT_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.heldAt()).isEqualTo(HELD_AT);
      assertThat(command.keep()).isEqualTo(KEEP);
      assertThat(command.problem()).isEqualTo(PROBLEM);
      assertThat(command.tryItem()).isEqualTo(TRY);
      assertThat(command.participantCount()).isEqualTo(PARTICIPANT_COUNT);
    }

    @Test
    @DisplayName("Keep・Problem・参加者数を省略しTryだけでも201で記録でき、省略した項目はコマンドではnullになる（任意項目）")
    void shouldAcceptOnlyTry() throws Exception {
      givenRecorded(null, null, TRY, null);

      MvcResult result = post(validBody().withItems(null, null, TRY).withParticipants(null));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Map<String, Object>>read(json, "$").get("keep")).isNull();
      assertThat(JsonPath.<Map<String, Object>>read(json, "$").get("participantCount")).isNull();
      RecordRetrospectiveCommand command = executedCommand();
      assertThat(command.keep()).isNull();
      assertThat(command.problem()).isNull();
      assertThat(command.tryItem()).isEqualTo(TRY);
      assertThat(command.participantCount()).isNull();
    }

    @Test
    @DisplayName("Keep・Problem・Tryが最大文字数ちょうど、参加者数が下限ちょうどのとき、201で記録できる（UC 制約2、ADR-002）")
    void shouldAcceptBoundaryValues() throws Exception {
      String keep = "あ".repeat(Retrospective.KEEP_MAX_LENGTH);
      String problem = "い".repeat(Retrospective.PROBLEM_MAX_LENGTH);
      String tryItem = "う".repeat(Retrospective.TRY_MAX_LENGTH);
      int participants = Retrospective.PARTICIPANT_COUNT_MIN;
      givenRecorded(keep, problem, tryItem, participants);

      MvcResult result =
          post(validBody().withItems(keep, problem, tryItem).withParticipants(participants));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      RecordRetrospectiveCommand command = executedCommand();
      assertThat(command.keep()).isEqualTo(keep);
      assertThat(command.problem()).isEqualTo(problem);
      assertThat(command.tryItem()).isEqualTo(tryItem);
      assertThat(command.participantCount()).isEqualTo(participants);
    }
  }

  @Nested
  @DisplayName("入力エラー（制約2、INF-AD-08 必須、数値でないID）")
  class InvalidInput {

    @Test
    @DisplayName("Keepが最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約2）")
    void shouldRejectTooLongKeep() throws Exception {
      String over = "あ".repeat(Retrospective.KEEP_MAX_LENGTH + 1);

      MvcResult result = post(validBody().withItems(over, PROBLEM, TRY));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("keep");
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("Problemが最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約2）")
    void shouldRejectTooLongProblem() throws Exception {
      String over = "い".repeat(Retrospective.PROBLEM_MAX_LENGTH + 1);

      MvcResult result = post(validBody().withItems(KEEP, over, TRY));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("problem");
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("Tryが最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約2）")
    void shouldRejectTooLongTry() throws Exception {
      String over = "う".repeat(Retrospective.TRY_MAX_LENGTH + 1);

      MvcResult result = post(validBody().withItems(KEEP, PROBLEM, over));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("try");
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("参加者数が下限を1下回るとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectParticipantCountBelowMinimum() throws Exception {
      MvcResult result =
          post(validBody().withParticipants(Retrospective.PARTICIPANT_COUNT_MIN - 1));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("participantCount");
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("開催日時が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（INF-AD-08 必須、R5）")
    void shouldRejectMissingHeldAt() throws Exception {
      MvcResult result = post(validBody().withHeldAt(null));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("heldAt");
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("開催日時が日時として読めないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectMalformedHeldAt() throws Exception {
      MvcResult result = post(validBody().withHeldAt("2026-13-40"));

      assertProblem(result, 400);
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("操作者IDが無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result = post(validBody().withActor(null));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("actorEmployeeId");
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("操作者IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericActor() throws Exception {
      MvcResult result = post(validBody().withActor("abc"));

      assertProblem(result, 400);
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("スプリントIDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericSprintId() throws Exception {
      MvcResult result = post("abc", validBody().json());

      assertProblem(result, 400);
      verifyNoInteractions(recordRetrospectiveCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post(String.valueOf(SPRINT_ID.value()), "{\"keep\":");

      assertProblem(result, 400);
      verifyNoInteractions(recordRetrospectiveCommandService);
    }
  }

  @Nested
  @DisplayName("コマンドが拒否した場合")
  class Rejected {

    @Test
    @DisplayName("スプリントが存在しないとき、404のProblem Detailsを返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      when(recordRetrospectiveCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Sprint not found: 5001"));

      MvcResult result = post(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者がSM・開発者でないとき、403のProblem Detailsを返す（ACT-03・ACT-04のみ）")
    void shouldReturnForbidden() throws Exception {
      when(recordRetrospectiveCommandService.execute(any()))
          .thenThrow(
              new ReleasePlanPermissionDeniedException(
                  "Only the scrum master or a developer of the product can record a retrospective"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("スプリントにレトロスペクティブがすでにあるとき、409のProblem Detailsを返し、detailはレトロスペクティブの重複を示す（INF-AD-08 単一性）")
    void shouldReturnConflictOnDuplicate() throws Exception {
      String message = "Retrospective already exists: sprint 5001";
      when(recordRetrospectiveCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（振り返り内容がすべて空白など、IllegalArgumentException）、400のProblem Detailsを返す（代替フロー3a）")
    void shouldReturnBadRequestOnIllegalArgument() throws Exception {
      when(recordRetrospectiveCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Keep, Problem or Try is required"));

      MvcResult result = post(validBody().withItems(" ", " ", " "));

      assertProblem(result, 400);
    }
  }
}
