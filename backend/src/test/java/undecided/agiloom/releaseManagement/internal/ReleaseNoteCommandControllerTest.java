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
 * リリースノート作成APIのテスト（UC-AD-004）。
 *
 * <p>例外の変換は既存の ReleasePlanExceptionHandler が担う（assignableTypes に ReleaseNoteCommandController を含める）ため、
 * 同じハンドラーを standalone の MockMvc に設定し、RFC 9457（application/problem+json）で返ることを確かめる。最大文字数は
 * ReleaseNote の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleaseNoteCommandControllerのテスト（UC-AD-004 リリースノートを作成する）")
class ReleaseNoteCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId RELEASE_NOTE_ID = SnowflakeId.of(9101L);
  private static final String CHANGES = "ログイン画面の表示速度を改善した";
  private static final String KNOWN_ISSUES = "Safari 16 で一覧の並び順が崩れることがある";
  private static final String UPGRADE_INSTRUCTIONS = "キャッシュを削除してから再ログインする";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 30);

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

  private MvcResult post(String releasePlanId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/release-plans/" + releasePlanId + "/release-note")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(String body) throws Exception {
    return post(String.valueOf(RELEASE_PLAN_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  private void givenCreated(
      String changes, @Nullable String knownIssues, @Nullable String upgradeInstructions) {
    ReleaseNote note =
        ReleaseNote.create(
            RELEASE_NOTE_ID,
            RELEASE_PLAN_ID,
            changes,
            knownIssues,
            upgradeInstructions,
            ACTOR_ID,
            CREATED_AT);
    when(createReleaseNoteCommandService.execute(any())).thenReturn(RELEASE_NOTE_ID);
    when(releaseNoteQueryService.findById(RELEASE_NOTE_ID)).thenReturn(Optional.of(note));
  }

  private CreateReleaseNoteCommand executedCommand() {
    ArgumentCaptor<CreateReleaseNoteCommand> captor =
        ArgumentCaptor.forClass(CreateReleaseNoteCommand.class);
    verify(createReleaseNoteCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("作成できる場合（基本フロー3〜5）")
  class Success {

    @Test
    @DisplayName("作成したとき、201でドラフトのリリースノートを返す（IDは文字列、公開日時は未設定）")
    void shouldReturnCreatedReleaseNote() throws Exception {
      givenCreated(CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
      assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
      assertThat(JsonPath.<Object>read(json, "$.changes")).isEqualTo(CHANGES);
      assertThat(JsonPath.<Object>read(json, "$.knownIssues")).isEqualTo(KNOWN_ISSUES);
      assertThat(JsonPath.<Object>read(json, "$.upgradeInstructions"))
          .isEqualTo(UPGRADE_INSTRUCTIONS);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DRAFT");
      assertThat(JsonPath.<Map<String, Object>>read(json, "$").get("publishedAt")).isNull();
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-14T10:30:00");
    }

    @Test
    @DisplayName("作成したとき、パスの計画IDと本文の内容をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenCreated(CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);

      post(validBody());

      CreateReleaseNoteCommand command = executedCommand();
      assertThat(command.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.changes()).isEqualTo(CHANGES);
      assertThat(command.knownIssues()).isEqualTo(KNOWN_ISSUES);
      assertThat(command.upgradeInstructions()).isEqualTo(UPGRADE_INSTRUCTIONS);
    }

    @Test
    @DisplayName("既知の問題・アップグレード手順を省略しても201で作成でき、コマンドではnullになる（任意項目）")
    void shouldAcceptMissingOptionalFields() throws Exception {
      givenCreated(CHANGES, null, null);

      MvcResult result = post(body("8001", CHANGES, null, null));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      CreateReleaseNoteCommand command = executedCommand();
      assertThat(command.knownIssues()).isNull();
      assertThat(command.upgradeInstructions()).isNull();
    }

    @Test
    @DisplayName("空白だけの既知の問題・アップグレード手順は入力エラーにしない（未入力として扱う）")
    void shouldNotRejectBlankOptionalFields() throws Exception {
      givenCreated(CHANGES, null, null);

      MvcResult result = post(body("8001", CHANGES, "  ", " "));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("変更内容・既知の問題・アップグレード手順が最大文字数ちょうどのとき、201で作成できる（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH);
      String knownIssues = "い".repeat(ReleaseNote.KNOWN_ISSUES_MAX_LENGTH);
      String upgradeInstructions = "う".repeat(ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH);
      givenCreated(changes, knownIssues, upgradeInstructions);

      MvcResult result = post(body("8001", changes, knownIssues, upgradeInstructions));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      CreateReleaseNoteCommand command = executedCommand();
      assertThat(command.changes()).isEqualTo(changes);
      assertThat(command.knownIssues()).isEqualTo(knownIssues);
      assertThat(command.upgradeInstructions()).isEqualTo(upgradeInstructions);
    }
  }

  @Nested
  @DisplayName("入力エラー（代替フロー3a・制約1・制約2、数値でないID）")
  class InvalidInput {

    @Test
    @DisplayName("変更内容が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectMissingChanges() throws Exception {
      MvcResult result = post(body("8001", null, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("changes");
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("変更内容が空文字のとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectEmptyChanges() throws Exception {
      MvcResult result = post(body("8001", "", KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("changes");
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("変更内容が空白だけのとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約1）")
    void shouldRejectBlankChanges() throws Exception {
      MvcResult result = post(body("8001", "   ", KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("changes");
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("変更内容が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない（制約2）")
    void shouldRejectTooLongChanges() throws Exception {
      String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH + 1);

      MvcResult result = post(body("8001", changes, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("changes");
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("既知の問題が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectTooLongKnownIssues() throws Exception {
      String knownIssues = "い".repeat(ReleaseNote.KNOWN_ISSUES_MAX_LENGTH + 1);

      MvcResult result = post(body("8001", CHANGES, knownIssues, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("knownIssues");
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("アップグレード手順が最大文字数を1文字超えるとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectTooLongUpgradeInstructions() throws Exception {
      String upgradeInstructions = "う".repeat(ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH + 1);

      MvcResult result = post(body("8001", CHANGES, KNOWN_ISSUES, upgradeInstructions));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("upgradeInstructions");
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("操作者IDが無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result = post(body(null, CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("actorEmployeeId");
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("操作者IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericActor() throws Exception {
      MvcResult result = post(body("abc", CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS));

      assertProblem(result, 400);
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("計画IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericReleasePlanId() throws Exception {
      MvcResult result = post("abc", validBody());

      assertProblem(result, 400);
      verifyNoInteractions(createReleaseNoteCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post("{\"changes\":");

      assertProblem(result, 400);
      verifyNoInteractions(createReleaseNoteCommandService);
    }
  }

  @Nested
  @DisplayName("コマンドが拒否した場合")
  class Rejected {

    @Test
    @DisplayName("計画が存在しないとき、404のProblem Detailsを返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      when(createReleaseNoteCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Release plan not found: 9001"));

      MvcResult result = post(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者がPO・開発者でないとき、403のProblem Detailsを返す（ACT-02・ACT-04のみ）")
    void shouldReturnForbidden() throws Exception {
      when(createReleaseNoteCommandService.execute(any()))
          .thenThrow(
              new ReleasePlanPermissionDeniedException(
                  "Only PO or developer can create a release note"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("計画にリリースノートがすでにあるとき、409のProblem Detailsを返し、detailはノートの重複を示す（INF-AD-02 単一性）")
    void shouldReturnConflictOnDuplicate() throws Exception {
      String message = "Release note already exists: release plan 9001";
      when(createReleaseNoteCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400のProblem Detailsを返す")
    void shouldReturnBadRequestOnIllegalArgument() throws Exception {
      when(createReleaseNoteCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Changes is required"));

      MvcResult result = post(validBody());

      assertProblem(result, 400);
    }
  }
}
