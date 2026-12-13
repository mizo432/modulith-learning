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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース計画のコマンドAPIのテスト（UC-AD-001 計画・UC-AD-002 更新）。
 *
 * <p>最大文字数は ReleasePlan の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleasePlanCommandControllerのテスト（UC-AD-001 リリースを計画する・UC-AD-002 リリースを更新する）")
class ReleasePlanCommandControllerTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final String NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final String DEPENDENCIES = "認証基盤 2.0 のリリース後に実施する";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 13, 10, 30);

  @Mock private PlanReleaseCommandService planReleaseCommandService;
  @Mock private UpdateReleaseCommandService updateReleaseCommandService;
  @Mock private ReleasePlanQueryService releasePlanQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new ReleasePlanCommandController(
                    planReleaseCommandService, updateReleaseCommandService, releasePlanQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** JSON の文字列値。null ならその項目を本文に含めない。 */
  private static String body(
      @Nullable String actorEmployeeId,
      @Nullable String name,
      @Nullable String targetVersion,
      @Nullable String plannedDate,
      @Nullable String dependencies) {
    StringBuilder json = new StringBuilder("{");
    append(json, "actorEmployeeId", actorEmployeeId);
    append(json, "name", name);
    append(json, "targetVersion", targetVersion);
    append(json, "plannedDate", plannedDate);
    append(json, "dependencies", dependencies);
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
    return body(
        String.valueOf(ACTOR_ID.value()), NAME, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES);
  }

  private MvcResult post(String productId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/products/" + productId + "/release-plans")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(String body) throws Exception {
    return post(String.valueOf(PRODUCT_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  private void givenPlanned(String name, String targetVersion, @Nullable String dependencies) {
    ReleasePlan plan =
        ReleasePlan.plan(
            RELEASE_PLAN_ID,
            PRODUCT_ID,
            name,
            targetVersion,
            PLANNED_DATE,
            dependencies,
            ACTOR_ID,
            CREATED_AT);
    when(planReleaseCommandService.execute(any())).thenReturn(RELEASE_PLAN_ID);
    when(releasePlanQueryService.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(plan));
  }

  private PlanReleaseCommand executedCommand() {
    ArgumentCaptor<PlanReleaseCommand> captor = ArgumentCaptor.forClass(PlanReleaseCommand.class);
    verify(planReleaseCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("登録できる場合（基本フロー3〜5）")
  class Success {

    @Test
    @DisplayName("計画したとき、201で計画中のリリース計画を返す（IDは文字列）")
    void shouldReturnCreatedReleasePlan() throws Exception {
      givenPlanned(NAME, TARGET_VERSION, DEPENDENCIES);

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.productId")).isEqualTo("1001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
      assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo(NAME);
      assertThat(JsonPath.<Object>read(json, "$.targetVersion")).isEqualTo(TARGET_VERSION);
      assertThat(JsonPath.<Object>read(json, "$.plannedDate")).isEqualTo("2027-01-15");
      assertThat(JsonPath.<Object>read(json, "$.dependencies")).isEqualTo(DEPENDENCIES);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("PLANNED");
    }

    @Test
    @DisplayName("計画したとき、パスのプロダクトIDと本文の内容をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenPlanned(NAME, TARGET_VERSION, DEPENDENCIES);

      post(validBody());

      PlanReleaseCommand command = executedCommand();
      assertThat(command.productId()).isEqualTo(PRODUCT_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.name()).isEqualTo(NAME);
      assertThat(command.targetVersion()).isEqualTo(TARGET_VERSION);
      assertThat(command.plannedDate()).isEqualTo(PLANNED_DATE);
      assertThat(command.dependencies()).isEqualTo(DEPENDENCIES);
    }

    @Test
    @DisplayName("依存関係を省略しても201で登録できる（依存関係は任意）")
    void shouldAcceptMissingDependencies() throws Exception {
      givenPlanned(NAME, TARGET_VERSION, null);

      MvcResult result =
          post(body("8001", NAME, TARGET_VERSION, PLANNED_DATE.toString(), null));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      assertThat(executedCommand().dependencies()).isNull();
    }

    @Test
    @DisplayName("空白だけの依存関係は入力エラーにしない（未入力として扱う、項目辞書 1.3）")
    void shouldNotRejectBlankDependencies() throws Exception {
      givenPlanned(NAME, TARGET_VERSION, null);

      MvcResult result = post(body("8001", NAME, TARGET_VERSION, PLANNED_DATE.toString(), "  "));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("リリース名・対象バージョン・依存関係が最大文字数ちょうどのとき、201で登録できる（ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH);
      String targetVersion = "あ".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH);
      String dependencies = "あ".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH);
      givenPlanned(name, targetVersion, dependencies);

      MvcResult result =
          post(body("8001", name, targetVersion, PLANNED_DATE.toString(), dependencies));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      PlanReleaseCommand command = executedCommand();
      assertThat(command.name()).isEqualTo(name);
      assertThat(command.targetVersion()).isEqualTo(targetVersion);
      assertThat(command.dependencies()).isEqualTo(dependencies);
    }
  }

  @Nested
  @DisplayName("必須項目の未入力（代替フロー3a・制約1）")
  class RequiredFields {

    @Test
    @DisplayName("リリース名が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingName() throws Exception {
      MvcResult result =
          post(body("8001", null, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("リリース名が空白のとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectBlankName() throws Exception {
      MvcResult result =
          post(body("8001", "  ", TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("対象バージョンが無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingTargetVersion() throws Exception {
      MvcResult result = post(body("8001", NAME, null, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("targetVersion");
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("対象バージョンが空白のとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectBlankTargetVersion() throws Exception {
      MvcResult result = post(body("8001", NAME, " ", PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("targetVersion");
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("計画日付が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingPlannedDate() throws Exception {
      MvcResult result = post(body("8001", NAME, TARGET_VERSION, null, DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("plannedDate");
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("計画日付が日付として読めないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectInvalidPlannedDate() throws Exception {
      MvcResult result = post(body("8001", NAME, TARGET_VERSION, "2027-13-40", DEPENDENCIES));

      assertProblem(result, 400);
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("操作者IDが無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result =
          post(body(null, NAME, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("actorEmployeeId");
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("操作者IDが空白のとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectBlankActor() throws Exception {
      MvcResult result =
          post(body(" ", NAME, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("操作者IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericActor() throws Exception {
      MvcResult result =
          post(body("abc", NAME, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("プロダクトIDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericProductId() throws Exception {
      MvcResult result = post("abc", validBody());

      assertProblem(result, 400);
      verifyNoInteractions(planReleaseCommandService);
    }
  }

  @Nested
  @DisplayName("最大文字数の超過（計画D3〜D5、ADR-002）")
  class MaxLength {

    @Test
    @DisplayName("リリース名が最大文字数を1文字超えるとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectTooLongName() throws Exception {
      String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH + 1);

      MvcResult result =
          post(body("8001", name, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("対象バージョンが最大文字数を1文字超えるとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectTooLongTargetVersion() throws Exception {
      String targetVersion = "あ".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH + 1);

      MvcResult result =
          post(body("8001", NAME, targetVersion, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("targetVersion");
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("依存関係が最大文字数を1文字超えるとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectTooLongDependencies() throws Exception {
      String dependencies = "あ".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH + 1);

      MvcResult result =
          post(body("8001", NAME, TARGET_VERSION, PLANNED_DATE.toString(), dependencies));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("dependencies");
      verifyNoInteractions(planReleaseCommandService);
    }
  }

  @Nested
  @DisplayName("コマンドが拒否した場合")
  class Rejected {

    @Test
    @DisplayName("操作者がPO・開発者でないとき、403のProblem Detailsを返す（ACT-02・ACT-04のみ）")
    void shouldReturnForbidden() throws Exception {
      when(planReleaseCommandService.execute(any()))
          .thenThrow(new ReleasePlanPermissionDeniedException("Only PO or developer can plan"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("同じリリース名・対象バージョンの計画があるとき、409のProblem Detailsを返す（INF-AD-01 単一性）")
    void shouldReturnConflictOnDuplicate() throws Exception {
      when(planReleaseCommandService.execute(any()))
          .thenThrow(new IllegalStateException("Release plan already exists"));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
    }

    @Test
    @DisplayName("同時の登録でDBの一意制約に違反したとき、409のProblem Detailsを返し、DBのメッセージは応答に含めない")
    void shouldReturnConflictOnUniqueViolation() throws Exception {
      String dbMessage = "duplicate key value violates unique constraint uk_releases_secret_detail";
      when(planReleaseCommandService.execute(any()))
          .thenThrow(new DataIntegrityViolationException(dbMessage));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(result.getResponse().getContentAsString())
          .doesNotContainIgnoringCase("duplicate key")
          .doesNotContainIgnoringCase("uk_releases_secret_detail");
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400のProblem Detailsを返す")
    void shouldReturnBadRequestOnIllegalArgument() throws Exception {
      when(planReleaseCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Release name is required"));

      MvcResult result = post(validBody());

      assertProblem(result, 400);
    }
  }

  // ---- UC-AD-002 リリースを更新する（PUT /api/v1/release-plans/{releasePlanId}） ----

  private MvcResult put(String releasePlanId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/release-plans/" + releasePlanId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String body) throws Exception {
    return put(String.valueOf(RELEASE_PLAN_ID.value()), body);
  }

  private void givenUpdated(String name, String targetVersion, @Nullable String dependencies) {
    ReleasePlan plan =
        ReleasePlan.plan(
            RELEASE_PLAN_ID,
            PRODUCT_ID,
            name,
            targetVersion,
            PLANNED_DATE,
            dependencies,
            ACTOR_ID,
            CREATED_AT);
    when(updateReleaseCommandService.execute(any())).thenReturn(RELEASE_PLAN_ID);
    when(releasePlanQueryService.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(plan));
  }

  private UpdateReleaseCommand executedUpdateCommand() {
    ArgumentCaptor<UpdateReleaseCommand> captor =
        ArgumentCaptor.forClass(UpdateReleaseCommand.class);
    verify(updateReleaseCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("更新できる場合（UC-AD-002 基本フロー4〜6）")
  class UpdateSuccess {

    @Test
    @DisplayName("更新したとき、200で更新後のリリース計画を返す（IDは文字列）")
    void shouldReturnUpdatedReleasePlan() throws Exception {
      givenUpdated(NAME, TARGET_VERSION, DEPENDENCIES);

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.productId")).isEqualTo("1001");
      assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo(NAME);
      assertThat(JsonPath.<Object>read(json, "$.targetVersion")).isEqualTo(TARGET_VERSION);
      assertThat(JsonPath.<Object>read(json, "$.plannedDate")).isEqualTo("2027-01-15");
      assertThat(JsonPath.<Object>read(json, "$.dependencies")).isEqualTo(DEPENDENCIES);
    }

    @Test
    @DisplayName("更新したとき、パスの計画IDと本文の内容を更新コマンドに渡し、計画コマンドは実行しない")
    void shouldPassRequestToUpdateCommand() throws Exception {
      givenUpdated(NAME, TARGET_VERSION, DEPENDENCIES);

      put(validBody());

      UpdateReleaseCommand command = executedUpdateCommand();
      assertThat(command.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.name()).isEqualTo(NAME);
      assertThat(command.targetVersion()).isEqualTo(TARGET_VERSION);
      assertThat(command.plannedDate()).isEqualTo(PLANNED_DATE);
      assertThat(command.dependencies()).isEqualTo(DEPENDENCIES);
      verifyNoInteractions(planReleaseCommandService);
    }

    @Test
    @DisplayName("依存関係を省略しても200で更新でき、コマンドの依存関係はnullになる（依存関係は任意）")
    void shouldAcceptMissingDependencies() throws Exception {
      givenUpdated(NAME, TARGET_VERSION, null);

      MvcResult result =
          put(body("8001", NAME, TARGET_VERSION, PLANNED_DATE.toString(), null));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedUpdateCommand().dependencies()).isNull();
    }

    @Test
    @DisplayName("空白だけの依存関係は入力エラーにしない（未入力として扱う、項目辞書 1.3）")
    void shouldNotRejectBlankDependencies() throws Exception {
      givenUpdated(NAME, TARGET_VERSION, null);

      MvcResult result = put(body("8001", NAME, TARGET_VERSION, PLANNED_DATE.toString(), "  "));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("リリース名・対象バージョン・依存関係が最大文字数ちょうどのとき、200で更新できる（ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH);
      String targetVersion = "あ".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH);
      String dependencies = "あ".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH);
      givenUpdated(name, targetVersion, dependencies);

      MvcResult result =
          put(body("8001", name, targetVersion, PLANNED_DATE.toString(), dependencies));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      UpdateReleaseCommand command = executedUpdateCommand();
      assertThat(command.name()).isEqualTo(name);
      assertThat(command.targetVersion()).isEqualTo(targetVersion);
      assertThat(command.dependencies()).isEqualTo(dependencies);
    }
  }

  @Nested
  @DisplayName("更新時の入力エラー（UC-AD-002 代替フロー4a・制約1、ADR-002）")
  class UpdateInvalidInput {

    @Test
    @DisplayName("リリース名が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingName() throws Exception {
      MvcResult result =
          put(body("8001", null, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("リリース名が空白のとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectBlankName() throws Exception {
      MvcResult result =
          put(body("8001", "  ", TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("対象バージョンが無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingTargetVersion() throws Exception {
      MvcResult result = put(body("8001", NAME, null, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("targetVersion");
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("対象バージョンが空白のとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectBlankTargetVersion() throws Exception {
      MvcResult result = put(body("8001", NAME, " ", PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("targetVersion");
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("計画日付が無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingPlannedDate() throws Exception {
      MvcResult result = put(body("8001", NAME, TARGET_VERSION, null, DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("plannedDate");
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("計画日付が日付として読めないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectInvalidPlannedDate() throws Exception {
      MvcResult result = put(body("8001", NAME, TARGET_VERSION, "2027-13-40", DEPENDENCIES));

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("操作者IDが無いとき、400のProblem Detailsとなり、detailに項目名を含み、コマンドは実行されない")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result =
          put(body(null, NAME, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("actorEmployeeId");
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("計画IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectNonNumericReleasePlanId() throws Exception {
      MvcResult result = put("abc", validBody());

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("リリース名が最大文字数を1文字超えるとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectTooLongName() throws Exception {
      String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH + 1);

      MvcResult result =
          put(body("8001", name, TARGET_VERSION, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("name");
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("対象バージョンが最大文字数を1文字超えるとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectTooLongTargetVersion() throws Exception {
      String targetVersion = "あ".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH + 1);

      MvcResult result =
          put(body("8001", NAME, targetVersion, PLANNED_DATE.toString(), DEPENDENCIES));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("targetVersion");
      verifyNoInteractions(updateReleaseCommandService);
    }

    @Test
    @DisplayName("依存関係が最大文字数を1文字超えるとき、400のProblem Detailsとなりコマンドは実行されない")
    void shouldRejectTooLongDependencies() throws Exception {
      String dependencies = "あ".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH + 1);

      MvcResult result =
          put(body("8001", NAME, TARGET_VERSION, PLANNED_DATE.toString(), dependencies));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("dependencies");
      verifyNoInteractions(updateReleaseCommandService);
    }
  }

  @Nested
  @DisplayName("更新コマンドが拒否した場合（UC-AD-002）")
  class UpdateRejected {

    @Test
    @DisplayName("計画が存在しないとき、404のProblem Detailsを返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      when(updateReleaseCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Release plan not found: 9001"));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者がPO・開発者でないとき、403のProblem Detailsを返す（ACT-02・ACT-04のみ）")
    void shouldReturnForbidden() throws Exception {
      when(updateReleaseCommandService.execute(any()))
          .thenThrow(new ReleasePlanPermissionDeniedException("Only PO or developer can update"));

      MvcResult result = put(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("別の計画と同じリリース名・対象バージョンになるとき、409のProblem Detailsを返す（INF-AD-01 単一性）")
    void shouldReturnConflictOnDuplicate() throws Exception {
      when(updateReleaseCommandService.execute(any()))
          .thenThrow(new IllegalStateException("Release plan already exists"));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
    }

    @Test
    @DisplayName("同時の更新で楽観ロックに失敗したとき、409のProblem Detailsを返す（version列による楽観ロック）")
    void shouldReturnConflictOnOptimisticLockFailure() throws Exception {
      when(updateReleaseCommandService.execute(any()))
          .thenThrow(new OptimisticLockingFailureException("Row was updated by another transaction"));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400のProblem Detailsを返す")
    void shouldReturnBadRequestOnIllegalArgument() throws Exception {
      when(updateReleaseCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Release name is required"));

      MvcResult result = put(validBody());

      assertProblem(result, 400);
    }
  }
}
