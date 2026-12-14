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
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノート更新API（PUT /api/v1/release-plans/{releasePlanId}/release-note）のテスト（UC-AD-005）。
 *
 * <p>例外の変換は既存の ReleasePlanExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。最大文字数は ReleaseNote の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleaseNoteCommandControllerのテスト（UC-AD-005 リリースノートを更新する）")
class UpdateReleaseNoteControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId NOTE_CREATED_BY = SnowflakeId.of(7501L);
  private static final SnowflakeId RELEASE_NOTE_ID = SnowflakeId.of(9101L);
  private static final String OLD_CHANGES = "ログイン画面の表示速度を改善した";
  private static final String CHANGES = "検索結果の件数表示を修正した";
  private static final String KNOWN_ISSUES = "大量データの CSV 出力に時間がかかる";
  private static final String UPGRADE_INSTRUCTIONS = "設定ファイルの search.limit を見直す";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 10, 9, 0);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 14, 10, 30);

  @Mock private CreateReleaseNoteCommandService createReleaseNoteCommandService;
  @Mock private UpdateReleaseNoteCommandService updateReleaseNoteCommandService;
  @Mock private ReleaseNoteQueryService releaseNoteQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new ReleaseNoteCommandController(
                    createReleaseNoteCommandService,
                    updateReleaseNoteCommandService,
                    releaseNoteQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** JSON の文字列値。null ならその項目を本文に含めない。 */
  private static String body(
      @Nullable String actorEmployeeId,
      @Nullable String changes,
      @Nullable String knownIssues,
      @Nullable String upgradeInstructions) {
    StringBuilder json = new StringBuilder("{");
    append(json, "actorEmployeeId", actorEmployeeId);
    append(json, "changes", changes);
    append(json, "knownIssues", knownIssues);
    append(json, "upgradeInstructions", upgradeInstructions);
    return json.append("}").toString();
  }

  private static void append(StringBuilder json, String field, @Nullable String value) {
    if (value == null) {
      return;
    }
    if (json.length() > 1) {
      json.append(",");
    }
    json.append("\"").append(field).append("\":\"").append(value).append("\"");
  }

  private static String validBody() {
    return body(String.valueOf(ACTOR_ID.value()), CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);
  }

  private MvcResult put(String releasePlanId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/release-plans/" + releasePlanId + "/release-note")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String body) throws Exception {
    return put(String.valueOf(RELEASE_PLAN_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  /** サービスが更新に成功し、更新後のノートを参照できる状態にする。 */
  private void givenUpdated(
      String changes, @Nullable String knownIssues, @Nullable String upgradeInstructions) {
    ReleaseNote note =
        ReleaseNote.create(
            RELEASE_NOTE_ID,
            RELEASE_PLAN_ID,
            OLD_CHANGES,
            null,
            null,
            NOTE_CREATED_BY,
            CREATED_AT);
    note.update(changes, knownIssues, upgradeInstructions, UPDATED_AT);
    when(updateReleaseNoteCommandService.execute(any())).thenReturn(RELEASE_NOTE_ID);
    when(releaseNoteQueryService.findById(RELEASE_NOTE_ID)).thenReturn(Optional.of(note));
  }

  private UpdateReleaseNoteCommand executedCommand() {
    ArgumentCaptor<UpdateReleaseNoteCommand> captor =
        ArgumentCaptor.forClass(UpdateReleaseNoteCommand.class);
    verify(updateReleaseNoteCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("更新できる場合（基本フロー4〜6）")
  class Success {

    @Test
    @DisplayName("更新したとき、200で更新後のリリースノートを返す（IDは文字列、作成者・作成日時は元のまま）")
    void shouldReturnUpdatedReleaseNote() throws Exception {
      givenUpdated(CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
      assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("7501");
      assertThat(JsonPath.<Object>read(json, "$.changes")).isEqualTo(CHANGES);
      assertThat(JsonPath.<Object>read(json, "$.knownIssues")).isEqualTo(KNOWN_ISSUES);
      assertThat(JsonPath.<Object>read(json, "$.upgradeInstructions"))
          .isEqualTo(UPGRADE_INSTRUCTIONS);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DRAFT");
      assertThat(JsonPath.<Map<String, Object>>read(json, "$").get("publishedAt")).isNull();
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-10T09:00:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-14T10:30:00");
    }

    @Test
    @DisplayName("更新したとき、パスの計画IDと本文の内容を更新コマンドに渡し、作成コマンドは実行しない")
    void shouldPassRequestToCommand() throws Exception {
      givenUpdated(CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);

      put(validBody());

      UpdateReleaseNoteCommand command = executedCommand();
      assertThat(command.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.changes()).isEqualTo(CHANGES);
      assertThat(command.knownIssues()).isEqualTo(KNOWN_ISSUES);
      assertThat(command.upgradeInstructions()).isEqualTo(UPGRADE_INSTRUCTIONS);
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("既知の問題・アップグレード手順を省略しても200で更新でき、コマンドではnullになる（任意項目）")
    void shouldAcceptMissingOptionalFields() throws Exception {
      givenUpdated(CHANGES, null, null);

      MvcResult result = put(body("8001", CHANGES, null, null));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      UpdateReleaseNoteCommand command = executedCommand();
      assertThat(command.knownIssues()).isNull();
      assertThat(command.upgradeInstructions()).isNull();
    }

    @Test
    @DisplayName("空白だけの既知の問題・アップグレード手順は入力エラーにしない（未入力として扱う）")
    void shouldNotRejectBlankOptionalFields() throws Exception {
      givenUpdated(CHANGES, null, null);

      MvcResult result = put(body("8001", CHANGES, "  ", " "));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("変更内容・既知の問題・アップグレード手順が最大文字数ちょうどのとき、200で更新できる（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH);
      String knownIssues = "い".repeat(ReleaseNote.KNOWN_ISSUES_MAX_LENGTH);
      String upgradeInstructions = "う".repeat(ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH);
      givenUpdated(changes, knownIssues, upgradeInstructions);

      MvcResult result = put(body("8001", changes, knownIssues, upgradeInstructions));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      UpdateReleaseNoteCommand command = executedCommand();
      assertThat(command.changes()).isEqualTo(changes);
      assertThat(command.knownIssues()).isEqualTo(knownIssues);
      assertThat(command.upgradeInstructions()).isEqualTo(upgradeInstructions);
    }
  }

  @Nested
  @DisplayName("入力エラー（代替フロー4a・制約1・制約2、数値でないID）")
  class InvalidInput {

    @Test
    @DisplayName("変更内容が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectMissingChanges() throws Exception {
      MvcResult result = put(body("8001", null, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("changes");
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("変更内容が空文字のとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectEmptyChanges() throws Exception {
      MvcResult result = put(body("8001", "", KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("changes");
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("変更内容が空白だけのとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectBlankChanges() throws Exception {
      MvcResult result = put(body("8001", "   ", KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("changes");
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("変更内容が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約2）")
    void shouldRejectTooLongChanges() throws Exception {
      String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH + 1);

      MvcResult result = put(body("8001", changes, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("changes");
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("既知の問題が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectTooLongKnownIssues() throws Exception {
      String knownIssues = "い".repeat(ReleaseNote.KNOWN_ISSUES_MAX_LENGTH + 1);

      MvcResult result = put(body("8001", CHANGES, knownIssues, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("knownIssues");
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("アップグレード手順が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectTooLongUpgradeInstructions() throws Exception {
      String upgradeInstructions = "う".repeat(ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH + 1);

      MvcResult result = put(body("8001", CHANGES, KNOWN_ISSUES, upgradeInstructions));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("upgradeInstructions");
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("操作者IDが無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result = put(body(null, CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("actorEmployeeId");
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("操作者IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericActor() throws Exception {
      MvcResult result = put(body("abc", CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("計画IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericReleasePlanId() throws Exception {
      MvcResult result = put("abc", validBody());

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseNoteCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = put("{\"changes\":");

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseNoteCommandService);
    }
  }

  @Nested
  @DisplayName("コマンドが拒否した場合")
  class Rejected {

    @Test
    @DisplayName("計画またはリリースノートが存在しないとき、404のProblem Detailsを返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      when(updateReleaseNoteCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Release note not found: release plan 9001"));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者がPO・開発者でないとき、403のProblem Detailsを返す（ACT-02・ACT-04のみ）")
    void shouldReturnForbidden() throws Exception {
      when(updateReleaseNoteCommandService.execute(any()))
          .thenThrow(
              new ReleasePlanPermissionDeniedException(
                  "Only PO or developer can update a release note"));

      MvcResult result = put(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("公開済み（終端状態）のノートのとき、409のProblem Detailsを返し、detailはサービスのメッセージになる")
    void shouldReturnConflictOnPublished() throws Exception {
      String message = "Release note cannot be updated in status PUBLISHED";
      when(updateReleaseNoteCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400のProblem Detailsを返す")
    void shouldReturnBadRequestOnIllegalArgument() throws Exception {
      when(updateReleaseNoteCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Changes is required"));

      MvcResult result = put(validBody());

      assertProblem(result, 400);
    }
  }
}
