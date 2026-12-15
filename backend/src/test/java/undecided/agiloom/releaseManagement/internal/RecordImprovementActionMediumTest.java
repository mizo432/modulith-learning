package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.springframework.dao.DataIntegrityViolationException;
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
import undecided.agiloom.releaseManagement.spi.ImprovementActionRecorded;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション記録（UC-AD-019）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam・Sprint・Retrospective を保存し、コマンド API（POST）から、レトロスペクティブ → スプリントを照会する
 * ポートの実装（sprintExecution 側）、権限の検証ポートの実装（productDiscovery 側）、レトロスペクティブごとの同一性、
 * improvement_actions の行の登録、EVT-AD-012（{@link ImprovementActionRecorded}）の受信までを通して確かめる。テストの準備のため
 * だけに他モジュールのリポジトリを使う（RecordRetrospectiveMediumTest と同じ方法）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  RecordImprovementActionMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("改善アクション記録の統合テスト（UC-AD-019）")
class RecordImprovementActionMediumTest {

  static final List<ImprovementActionRecorded> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ImprovementActionRecordedRecorder improvementActionRecordedRecorder() {
      return new ImprovementActionRecordedRecorder();
    }
  }

  static class ImprovementActionRecordedRecorder {
    @EventListener
    void on(ImprovementActionRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_190_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_190_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_190_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_190_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String NAME = "レビュー担当の輪番制";
  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final String DUE_DATE_TEXT = "2027-01-15";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private RetrospectiveRepository retrospectiveRepository;
  @Autowired private ImprovementActionRepository improvementActionRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_900_000L;

  private SnowflakeId retrospectiveId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    retrospectiveId = createRetrospective(createSprint(createProductWithTeam(), null));
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product = createProduct();
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("AD改善アクション統合テスト用チーム")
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
            .name("AD改善アクション統合テスト用プロダクト")
            .description("UC-AD-019")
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

  private static String body(
      SnowflakeId actorId, String name, String content, String assignee, String dueDate) {
    return "{\"actorEmployeeId\":\"%d\",\"name\":\"%s\",\"content\":\"%s\",\"assignee\":\"%s\",\"dueDate\":\"%s\"}"
        .formatted(actorId.value(), name, content, assignee, dueDate);
  }

  private static String validBody(SnowflakeId actorId) {
    return body(actorId, NAME, CONTENT, ASSIGNEE, DUE_DATE_TEXT);
  }

  private MvcResult post(SnowflakeId targetRetrospectiveId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/retrospectives/"
                            + targetRetrospectiveId.value()
                            + "/improvement-actions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(String body) throws Exception {
    return post(retrospectiveId, body);
  }

  /**
   * 対象レトロスペクティブの改善アクションの行（1 件）を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、
   * ID ではなくレトロスペクティブ ID で行を特定する。
   */
  private Map<String, Object> rowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT retrospective_id, name, content, assignee, due_date, status, created_by, version,"
            + " created_at, updated_at"
            + " FROM undecided_ag.improvement_actions WHERE retrospective_id = ?",
        retrospectiveId.value());
  }

  private long countInDb(SnowflakeId targetRetrospectiveId) {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.improvement_actions WHERE retrospective_id = ?",
            Long.class,
            targetRetrospectiveId.value()));
  }

  private long countInDb() {
    return countInDb(retrospectiveId);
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

  private void assertNotRecorded(SnowflakeId targetRetrospectiveId) {
    assertThat(countInDb(targetRetrospectiveId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー3〜5、後置条件） ----

  @Test
  @DisplayName("SMが記録したとき、201で未着手の改善アクションを返し、improvement_actionsに入力内容・未着手・作成者SM・version 0の行が1件登録される")
  void shouldRecordRowByScrumMaster() throws Exception {
    MvcResult result = post(validBody(SM_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.retrospectiveId"))
        .isEqualTo(String.valueOf(retrospectiveId.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("NOT_STARTED");
    assertThat(JsonPath.<Object>read(json, "$.dueDate")).isEqualTo(DUE_DATE_TEXT);

    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("name")).isEqualTo(NAME);
    assertThat(row.get("content")).isEqualTo(CONTENT);
    assertThat(row.get("assignee")).isEqualTo(ASSIGNEE);
    assertThat(date(row, "due_date")).isEqualTo(DUE_DATE);
    assertThat(row.get("status")).isEqualTo("NOT_STARTED");
    assertThat(number(row, "created_by")).isEqualTo(SM_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
  }

  @Test
  @DisplayName("記録したとき、ImprovementActionRecorded（EVT-AD-012）が1回発行され、応答のID・レトロスペクティブID・アクション名・内容・担当者・期限・作成者SMを持つ（後置条件）")
  void shouldPublishImprovementActionRecordedOnce() throws Exception {
    MvcResult result = post(validBody(SM_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ImprovementActionRecorded event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.improvementActionId().value())).isEqualTo(responseId);
    assertThat(event.retrospectiveId()).isEqualTo(retrospectiveId);
    assertThat(event.name()).isEqualTo(NAME);
    assertThat(event.content()).isEqualTo(CONTENT);
    assertThat(event.assignee()).isEqualTo(ASSIGNEE);
    assertThat(event.dueDate()).isEqualTo(DUE_DATE);
    assertThat(event.createdBy()).isEqualTo(SM_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した作成日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.createdAt())
        .isCloseTo(dateTime(rowInDb(), "created_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("開発者（PO・SMでないメンバー）も記録でき、作成者は開発者になる（ACT-04）")
  void shouldAllowDeveloper() throws Exception {
    MvcResult result = post(validBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(number(rowInDb(), "created_by")).isEqualTo(DEVELOPER_ID.value());
    assertThat(RECORDED_EVENTS)
        .singleElement()
        .satisfies(event -> assertThat(event.createdBy()).isEqualTo(DEVELOPER_ID));
  }

  @Test
  @DisplayName("内容が最大文字数ちょうどのとき、201で記録され、そのまま保存される（UC 制約2、ADR-002）")
  void shouldStoreMaxLengthContent() throws Exception {
    String content = "い".repeat(ImprovementAction.CONTENT_MAX_LENGTH);

    MvcResult result = post(body(SM_ID, NAME, content, ASSIGNEE, DUE_DATE_TEXT));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowInDb().get("content")).isEqualTo(content);
  }

  // ---- 入力エラー（代替フロー3a・制約1・制約2） ----

  @Test
  @DisplayName("内容が最大文字数を1文字超えるとき、400となり行は登録されずイベントも発行されない（制約2）")
  void shouldRejectTooLongContent() throws Exception {
    String over = "い".repeat(ImprovementAction.CONTENT_MAX_LENGTH + 1);

    MvcResult result = post(body(SM_ID, NAME, over, ASSIGNEE, DUE_DATE_TEXT));

    assertProblem(result, 400);
    assertNotRecorded(retrospectiveId);
  }

  @Test
  @DisplayName("担当者が空白だけのとき、400となり行は登録されずイベントも発行されない（制約1）")
  void shouldRejectBlankAssignee() throws Exception {
    MvcResult result = post(body(SM_ID, NAME, CONTENT, "  ", DUE_DATE_TEXT));

    assertProblem(result, 400);
    assertNotRecorded(retrospectiveId);
  }

  // ---- 権限（ACT-03・ACT-04 のみ、BUC-AD-08 制約2） ----

  @Test
  @DisplayName("PO（SMでも開発者でもない）が記録したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectProductOwner() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertProblem(result, 403);
    assertNotRecorded(retrospectiveId);
  }

  @Test
  @DisplayName("チーム外の従業員が記録したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    MvcResult result = post(validBody(OUTSIDER_ID));

    assertProblem(result, 403);
    assertNotRecorded(retrospectiveId);
  }

  @Test
  @DisplayName("チームのないプロダクトのスプリントのレトロスペクティブでは、403となり行は登録されずイベントも発行されない")
  void shouldRejectWhenProductHasNoTeam() throws Exception {
    SnowflakeId teamlessRetrospectiveId =
        createRetrospective(createSprint(createProduct().getId(), null));

    MvcResult result = post(teamlessRetrospectiveId, validBody(SM_ID));

    assertProblem(result, 403);
    assertNotRecorded(teamlessRetrospectiveId);
  }

  // ---- 前置条件（レトロスペクティブとそのスプリントが存在すること） ----

  @Test
  @DisplayName("存在しないレトロスペクティブIDに記録したとき、404となり行は登録されずイベントも発行されない")
  void shouldReturnNotFoundForMissingRetrospective() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = post(missingId, validBody(SM_ID));

    assertProblem(result, 404);
    assertNotRecorded(missingId);
  }

  @Test
  @DisplayName("論理削除済みのスプリントのレトロスペクティブに記録したとき、404となり行は登録されずイベントも発行されない")
  void shouldReturnNotFoundForRetrospectiveOfDeletedSprint() throws Exception {
    SnowflakeId retrospectiveOfDeletedSprint =
        createRetrospective(createSprint(createProductWithTeam(), CREATED_AT));

    MvcResult result = post(retrospectiveOfDeletedSprint, validBody(SM_ID));

    assertProblem(result, 404);
    assertNotRecorded(retrospectiveOfDeletedSprint);
  }

  // ---- 同一性（INF-AD-09: アクション名・担当者・期限が同じなら同じ改善アクション、R7） ----

  @Test
  @DisplayName("同じレトロスペクティブに同じアクション名・担当者・期限で2回目の記録をしたとき、409となり、行は1件のまま最初の内容が残り、イベントは最初の1回だけ")
  void shouldRejectSameActionInSameRetrospective() throws Exception {
    post(validBody(SM_ID));

    MvcResult second = post(body(DEVELOPER_ID, NAME, "別の内容", ASSIGNEE, DUE_DATE_TEXT));

    assertProblem(second, 409);
    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("content")).isEqualTo(CONTENT);
    assertThat(number(row, "created_by")).isEqualTo(SM_ID.value());
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("同じレトロスペクティブでも期限が異なれば別の改善アクションとして201で記録できる（同一性はアクション名・担当者・期限の組）")
  void shouldAcceptSameNameAndAssigneeWithDifferentDueDate() throws Exception {
    post(validBody(SM_ID));

    MvcResult second = post(body(SM_ID, NAME, CONTENT, ASSIGNEE, "2027-02-15"));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(countInDb()).isEqualTo(2);
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  @Test
  @DisplayName("別のレトロスペクティブなら、同じアクション名・担当者・期限でも201で記録できる（同一性の範囲はレトロスペクティブごと、R7）")
  void shouldAcceptSameActionInAnotherRetrospective() throws Exception {
    SnowflakeId anotherRetrospectiveId =
        createRetrospective(createSprint(createProductWithTeam(), null));
    post(validBody(SM_ID));

    MvcResult second = post(anotherRetrospectiveId, validBody(SM_ID));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(countInDb()).isEqualTo(1);
    assertThat(countInDb(anotherRetrospectiveId)).isEqualTo(1);
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  @Test
  @DisplayName("事前の存在確認をすり抜けて同じ改善アクションを保存しようとしても、一意制約で拒否される（同時の記録への備え）")
  void shouldRejectSameActionByUniqueConstraint() {
    improvementActionRepository.saveAndFlush(
        ImprovementAction.record(
            SnowflakeId.of(nextId++),
            retrospectiveId,
            NAME,
            CONTENT,
            ASSIGNEE,
            DUE_DATE,
            SM_ID,
            CREATED_AT));

    assertThatThrownBy(
            () ->
                improvementActionRepository.saveAndFlush(
                    ImprovementAction.record(
                        SnowflakeId.of(nextId++),
                        retrospectiveId,
                        NAME,
                        "別の内容",
                        ASSIGNEE,
                        DUE_DATE,
                        DEVELOPER_ID,
                        CREATED_AT)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
