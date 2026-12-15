package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;
import undecided.agiloom.releaseManagement.spi.ImprovementActionUpdated;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション更新（UC-AD-020）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam・Sprint・Retrospective・ImprovementAction を保存し、コマンド API（PUT）から、レトロスペクティブ →
 * スプリントを照会するポートの実装（sprintExecution 側）、権限の検証ポートの実装（productDiscovery 側）、improvement_actions の行の
 * 更新（version による楽観ロック）、EVT-AD-013（{@link ImprovementActionUpdated}）の受信までを通して確かめる。テストの準備のため
 * だけに他モジュールのリポジトリを使う（RecordImprovementActionMediumTest と同じ方法）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  UpdateImprovementActionMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("改善アクション更新の統合テスト（UC-AD-020）")
class UpdateImprovementActionMediumTest {

  static final List<ImprovementActionUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ImprovementActionUpdatedRecorder improvementActionUpdatedRecorder() {
      return new ImprovementActionUpdatedRecorder();
    }
  }

  static class ImprovementActionUpdatedRecorder {
    @EventListener
    void on(ImprovementActionUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_200_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_200_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_200_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_200_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String NAME = "レビュー担当の輪番制";
  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);

  private static final String PROGRESS = "初週は3日だけ輪番が回った";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private RetrospectiveRepository retrospectiveRepository;
  @Autowired private ImprovementActionRepository improvementActionRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 2_000_000L;

  private SnowflakeId retrospectiveId;
  private SnowflakeId improvementActionId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    retrospectiveId = createRetrospective(createSprint(createProductWithTeam(), null));
    improvementActionId = createAction(retrospectiveId);
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product = createProduct();
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("AD改善アクション更新統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("PO")
            .smEmployeeId(SM_ID)
            .smName("SM")
            .memberEmployeeIds(List.of(PO_ID, SM_ID, DEVELOPER_ID))
            .product(product)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return product.getId();
  }

  private Product createProduct() {
    return productRepository.save(
        Product.builder()
            .id(SnowflakeId.of(nextId++))
            .name("AD改善アクション更新統合テスト用プロダクト")
            .description("UC-AD-020")
            .status(ProductStatus.ACTIVE)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
  }

  /** プロダクトのスプリントを保存し、DB に反映する。deletedAt を渡すと論理削除済みのスプリントになる。 */
  private SnowflakeId createSprint(SnowflakeId productId, @Nullable LocalDateTime deletedAt) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(productId)
            .sprintNumber((int) (nextId % 100_000))
            .title("Sprint 1")
            .status(SprintStatus.COMPLETED)
            .teamId(SnowflakeId.of(nextId++))
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .deletedAt(deletedAt)
            .build());
    entityManager.flush();
    return id;
  }

  /** スプリントのレトロスペクティブを保存し、DB に反映する。 */
  private SnowflakeId createRetrospective(SnowflakeId sprintId) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    retrospectiveRepository.saveAndFlush(
        Retrospective.record(
            id,
            sprintId,
            LocalDateTime.of(2026, 12, 14, 15, 0),
            null,
            null,
            "レビュー担当を毎朝決める",
            null,
            SM_ID,
            CREATED_AT));
    return id;
  }

  /** SM が作成日時 CREATED_AT で記録した未着手の改善アクションを保存し、DB に反映する。 */
  private SnowflakeId createAction(SnowflakeId targetRetrospectiveId) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    improvementActionRepository.saveAndFlush(
        ImprovementAction.record(
            id, targetRetrospectiveId, NAME, CONTENT, ASSIGNEE, DUE_DATE, SM_ID, CREATED_AT));
    return id;
  }

  /**
   * 対象の改善アクションの状態を DB の行で直接書き換える。前提の状態を作るためだけに使い、サービスが DB から読み直すよう永続化
   * コンテキストを空にする。
   */
  private void setStatusInDb(ImprovementActionStatus status) {
    jdbcTemplate.update(
        "UPDATE undecided_ag.improvement_actions SET status = ? WHERE retrospective_id = ?",
        status.name(),
        retrospectiveId.value());
    entityManager.clear();
  }

  private static String body(SnowflakeId actorId, String progress, String status) {
    return "{\"actorEmployeeId\":\"%d\",\"progress\":\"%s\",\"status\":\"%s\"}"
        .formatted(actorId.value(), progress, status);
  }

  private static String validBody(SnowflakeId actorId) {
    return body(actorId, PROGRESS, ImprovementActionStatus.IN_PROGRESS.name());
  }

  private MvcResult put(String targetRetrospectiveId, String targetActionId, String body)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/retrospectives/"
                            + targetRetrospectiveId
                            + "/improvement-actions/"
                            + targetActionId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の UPDATE を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult put(SnowflakeId targetRetrospectiveId, SnowflakeId targetActionId, String body)
      throws Exception {
    return put(
        String.valueOf(targetRetrospectiveId.value()),
        String.valueOf(targetActionId.value()),
        body);
  }

  private MvcResult put(String body) throws Exception {
    return put(retrospectiveId, improvementActionId, body);
  }

  /**
   * レトロスペクティブの改善アクションの行（1 件）を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、
   * ID ではなくレトロスペクティブ ID で行を特定する（レトロスペクティブごとに改善アクションは 1 件だけ用意する）。
   */
  private Map<String, Object> rowInDb(SnowflakeId targetRetrospectiveId) {
    return jdbcTemplate.queryForMap(
        "SELECT retrospective_id, name, content, assignee, due_date, status, progress,"
            + " created_by, version, created_at, updated_at"
            + " FROM undecided_ag.improvement_actions WHERE retrospective_id = ?",
        targetRetrospectiveId.value());
  }

  private Map<String, Object> rowInDb() {
    return rowInDb(retrospectiveId);
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static LocalDateTime dateTime(Map<String, Object> row, String column) {
    return ((Timestamp) Objects.requireNonNull(row.get(column))).toLocalDateTime();
  }

  private static LocalDate date(Map<String, Object> row, String column) {
    return ((Date) Objects.requireNonNull(row.get(column))).toLocalDate();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  /** 行の進捗・version・更新日時が記録したときのままで、状態が指定の値であることを確かめる。 */
  private static void assertRowUnchanged(
      Map<String, Object> row, ImprovementActionStatus status) {
    assertThat(row.get("progress")).isNull();
    assertThat(row.get("status")).isEqualTo(status.name());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(CREATED_AT);
  }

  private void assertRejected(MvcResult result, int status) {
    assertProblem(result, status);
    assertRowUnchanged(rowInDb(), ImprovementActionStatus.NOT_STARTED);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー4〜6、後置条件） ----

  @Test
  @DisplayName("SMが更新したとき、200で更新後の改善アクションを返し、improvement_actionsの同じ行が進捗・状態・更新日時を新しい値にしてversion 1になる")
  void shouldUpdateRowByScrumMaster() throws Exception {
    MvcResult result = put(validBody(SM_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id"))
        .isEqualTo(String.valueOf(improvementActionId.value()));
    assertThat(JsonPath.<Object>read(json, "$.progress")).isEqualTo(PROGRESS);
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("IN_PROGRESS");

    Map<String, Object> row = rowInDb();
    assertThat(row.get("progress")).isEqualTo(PROGRESS);
    assertThat(row.get("status")).isEqualTo("IN_PROGRESS");
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "updated_at")).isAfter(CREATED_AT);
  }

  @Test
  @DisplayName("更新しても、アクション名・内容・担当者・期限・作成者（SM）・作成日時の列は変わらない（P4・P6）")
  void shouldKeepNonEditableColumns() throws Exception {
    put(validBody(DEVELOPER_ID));

    Map<String, Object> row = rowInDb();
    assertThat(row.get("name")).isEqualTo(NAME);
    assertThat(row.get("content")).isEqualTo(CONTENT);
    assertThat(row.get("assignee")).isEqualTo(ASSIGNEE);
    assertThat(date(row, "due_date")).isEqualTo(DUE_DATE);
    assertThat(number(row, "created_by")).isEqualTo(SM_ID.value());
    assertThat(dateTime(row, "created_at")).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("本文にアクション名・内容・担当者・期限を含めても、それらは更新しない（UC の修正対象は進捗と状態だけ、P4）")
  void shouldIgnoreNonEditableFieldsInBody() throws Exception {
    String bodyWithOtherFields =
        ("{\"actorEmployeeId\":\"%d\",\"progress\":\"%s\",\"status\":\"IN_PROGRESS\","
                + "\"name\":\"別の名前\",\"content\":\"別の内容\",\"assignee\":\"別の担当者\","
                + "\"dueDate\":\"2027-03-31\"}")
            .formatted(SM_ID.value(), PROGRESS);

    MvcResult result = put(bodyWithOtherFields);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("name")).isEqualTo(NAME);
    assertThat(row.get("content")).isEqualTo(CONTENT);
    assertThat(row.get("assignee")).isEqualTo(ASSIGNEE);
    assertThat(date(row, "due_date")).isEqualTo(DUE_DATE);
  }

  @Test
  @DisplayName("更新したとき、ImprovementActionUpdated（EVT-AD-013）が1回発行され、改善アクションID・レトロスペクティブID・進捗・状態・更新者SM・保存した更新日時を持つ（後置条件）")
  void shouldPublishImprovementActionUpdatedOnce() throws Exception {
    put(validBody(SM_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ImprovementActionUpdated event = RECORDED_EVENTS.get(0);
    assertThat(event.improvementActionId()).isEqualTo(improvementActionId);
    assertThat(event.retrospectiveId()).isEqualTo(retrospectiveId);
    assertThat(event.progress()).isEqualTo(PROGRESS);
    assertThat(event.status()).isEqualTo(ImprovementActionStatus.IN_PROGRESS);
    assertThat(event.updatedBy()).isEqualTo(SM_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した更新日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.updatedAt())
        .isCloseTo(dateTime(rowInDb(), "updated_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("開発者（PO・SMでないメンバー）も更新でき、イベントの更新者は開発者になる（ACT-04）")
  void shouldAllowDeveloper() throws Exception {
    MvcResult result = put(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(rowInDb().get("status")).isEqualTo("IN_PROGRESS");
    assertThat(RECORDED_EVENTS)
        .singleElement()
        .satisfies(event -> assertThat(event.updatedBy()).isEqualTo(DEVELOPER_ID));
  }

  @Test
  @DisplayName("未着手→実行中→完了→効果確認中と順に更新でき、行は毎回の進捗・状態になり、versionは3、イベントは3回発行される（INF-AD-09 状態遷移）")
  void shouldAdvanceStepByStepToEffectVerifying() throws Exception {
    MvcResult first = put(body(SM_ID, "着手した", "IN_PROGRESS"));
    MvcResult second = put(body(DEVELOPER_ID, "輪番が定着した", "COMPLETED"));
    MvcResult third = put(body(SM_ID, "効果を測っている", "EFFECT_VERIFYING"));

    assertThat(first.getResponse().getStatus()).isEqualTo(200);
    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    assertThat(third.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("status")).isEqualTo("EFFECT_VERIFYING");
    assertThat(row.get("progress")).isEqualTo("効果を測っている");
    assertThat(number(row, "version")).isEqualTo(3);
    assertThat(RECORDED_EVENTS)
        .extracting(ImprovementActionUpdated::status)
        .containsExactly(
            ImprovementActionStatus.IN_PROGRESS,
            ImprovementActionStatus.COMPLETED,
            ImprovementActionStatus.EFFECT_VERIFYING);
  }

  @Test
  @DisplayName("状態を変えずに進捗だけを修正したとき、200で進捗が更新され、状態は未着手のまま（P3）")
  void shouldUpdateProgressOnly() throws Exception {
    MvcResult result = put(body(SM_ID, PROGRESS, "NOT_STARTED"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("progress")).isEqualTo(PROGRESS);
    assertThat(row.get("status")).isEqualTo("NOT_STARTED");
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("進捗が最大文字数ちょうどのとき、200で更新され、そのまま保存される（ADR-002）")
  void shouldStoreMaxLengthProgress() throws Exception {
    String progress = "い".repeat(ImprovementAction.PROGRESS_MAX_LENGTH);

    MvcResult result = put(body(SM_ID, progress, "IN_PROGRESS"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(rowInDb().get("progress")).isEqualTo(progress);
  }

  // ---- 入力エラー（代替フロー4a・制約1） ----

  @Test
  @DisplayName("進捗が最大文字数を1文字超えるとき、400となり行は変わらずイベントも発行されない（ADR-002）")
  void shouldRejectTooLongProgress() throws Exception {
    String over = "い".repeat(ImprovementAction.PROGRESS_MAX_LENGTH + 1);

    assertRejected(put(body(SM_ID, over, "IN_PROGRESS")), 400);
  }

  @Test
  @DisplayName("進捗が空白だけのとき、400となり行は変わらずイベントも発行されない（制約1）")
  void shouldRejectBlankProgress() throws Exception {
    assertRejected(put(body(SM_ID, "   ", "IN_PROGRESS")), 400);
  }

  @Test
  @DisplayName("状態を省略したとき、400となり行は変わらずイベントも発行されない")
  void shouldRejectMissingStatus() throws Exception {
    String bodyWithoutStatus =
        "{\"actorEmployeeId\":\"%d\",\"progress\":\"%s\"}".formatted(SM_ID.value(), PROGRESS);

    assertRejected(put(bodyWithoutStatus), 400);
  }

  // ---- 状態遷移ルール（制約2）と終端状態 ----

  @Test
  @DisplayName("未着手から完了へ飛び越すとき、409となり行は変わらずイベントも発行されない（制約2）")
  void shouldRejectSkippingTransition() throws Exception {
    assertRejected(put(body(SM_ID, PROGRESS, "COMPLETED")), 409);
  }

  @Test
  @DisplayName("完了から実行中へ後戻りするとき、409となり、行の状態・進捗・versionは変わらずイベントも発行されない（制約2）")
  void shouldRejectGoingBack() throws Exception {
    setStatusInDb(ImprovementActionStatus.COMPLETED);

    MvcResult result = put(body(SM_ID, PROGRESS, "IN_PROGRESS"));

    assertProblem(result, 409);
    assertRowUnchanged(rowInDb(), ImprovementActionStatus.COMPLETED);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("効果確認中（終端状態）の改善アクションは、同じ状態で進捗だけを修正する場合も409となり、行の状態・進捗・versionは変わらずイベントも発行されない")
  void shouldRejectUpdateOfTerminalAction() throws Exception {
    setStatusInDb(ImprovementActionStatus.EFFECT_VERIFYING);

    MvcResult result = put(body(SM_ID, PROGRESS, "EFFECT_VERIFYING"));

    assertProblem(result, 409);
    assertRowUnchanged(rowInDb(), ImprovementActionStatus.EFFECT_VERIFYING);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 権限（ACT-03・ACT-04 のみ、BUC-AD-08 制約2） ----

  @Test
  @DisplayName("PO（SMでも開発者でもない）が更新したとき、403となり行は変わらずイベントも発行されない")
  void shouldRejectProductOwner() throws Exception {
    assertRejected(put(validBody(PO_ID)), 403);
  }

  @Test
  @DisplayName("チーム外の従業員が更新したとき、403となり行は変わらずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    assertRejected(put(validBody(OUTSIDER_ID)), 403);
  }

  @Test
  @DisplayName("チームのないプロダクトのスプリントのレトロスペクティブの改善アクションでは、403となり行は変わらずイベントも発行されない")
  void shouldRejectWhenProductHasNoTeam() throws Exception {
    SnowflakeId teamlessRetrospectiveId =
        createRetrospective(createSprint(createProduct().getId(), null));
    SnowflakeId teamlessActionId = createAction(teamlessRetrospectiveId);

    MvcResult result = put(teamlessRetrospectiveId, teamlessActionId, validBody(SM_ID));

    assertProblem(result, 403);
    assertRowUnchanged(rowInDb(teamlessRetrospectiveId), ImprovementActionStatus.NOT_STARTED);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（改善アクションが存在すること） ----

  @Test
  @DisplayName("存在しないレトロスペクティブIDを指定したとき、404となり行は変わらずイベントも発行されない")
  void shouldReturnNotFoundForMissingRetrospective() throws Exception {
    SnowflakeId missingRetrospectiveId = SnowflakeId.of(nextId++);

    assertRejected(put(missingRetrospectiveId, improvementActionId, validBody(SM_ID)), 404);
  }

  @Test
  @DisplayName("存在しない改善アクションIDを指定したとき、404となり行は変わらずイベントも発行されない（前置条件）")
  void shouldReturnNotFoundForMissingAction() throws Exception {
    SnowflakeId missingActionId = SnowflakeId.of(nextId++);

    assertRejected(put(retrospectiveId, missingActionId, validBody(SM_ID)), 404);
  }

  @Test
  @DisplayName("別のレトロスペクティブに属する改善アクションを指定したとき、404となり、その改善アクションの行も対象のレトロスペクティブの行も変わらずイベントも発行されない")
  void shouldReturnNotFoundForActionOfAnotherRetrospective() throws Exception {
    SnowflakeId anotherRetrospectiveId =
        createRetrospective(createSprint(createProductWithTeam(), null));
    SnowflakeId anotherActionId = createAction(anotherRetrospectiveId);

    MvcResult result = put(retrospectiveId, anotherActionId, validBody(SM_ID));

    assertProblem(result, 404);
    assertRowUnchanged(rowInDb(anotherRetrospectiveId), ImprovementActionStatus.NOT_STARTED);
    assertRowUnchanged(rowInDb(), ImprovementActionStatus.NOT_STARTED);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("論理削除済みのスプリントのレトロスペクティブの改善アクションを更新したとき、404となり行は変わらずイベントも発行されない")
  void shouldReturnNotFoundForActionOfDeletedSprint() throws Exception {
    SnowflakeId retrospectiveOfDeletedSprint =
        createRetrospective(createSprint(createProductWithTeam(), CREATED_AT));
    SnowflakeId actionOfDeletedSprint = createAction(retrospectiveOfDeletedSprint);

    MvcResult result = put(retrospectiveOfDeletedSprint, actionOfDeletedSprint, validBody(SM_ID));

    assertProblem(result, 404);
    assertRowUnchanged(rowInDb(retrospectiveOfDeletedSprint), ImprovementActionStatus.NOT_STARTED);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
