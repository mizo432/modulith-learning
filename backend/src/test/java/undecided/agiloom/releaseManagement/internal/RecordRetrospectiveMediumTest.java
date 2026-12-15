package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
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
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveRecorded;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブ記録（UC-AD-017）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam・Sprint を保存し、コマンド API（POST）から、スプリントを照会するポートの実装（sprintExecution 側）、
 * 権限の検証ポートの実装（productDiscovery 側）、スプリントごとに 1 つの単一性、retrospectives の行の登録、EVT-AD-011
 * （{@link RetrospectiveRecorded}）の受信までを通して確かめる。テストの準備のためだけに他モジュールのリポジトリを使う
 * （SetReviewAgendaMediumTest と同じ方法）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  RecordRetrospectiveMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("レトロスペクティブ記録の統合テスト（UC-AD-017）")
class RecordRetrospectiveMediumTest {

  static final List<RetrospectiveRecorded> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    RetrospectiveRecordedRecorder retrospectiveRecordedRecorder() {
      return new RetrospectiveRecordedRecorder();
    }
  }

  static class RetrospectiveRecordedRecorder {
    @EventListener
    void on(RetrospectiveRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_170_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_170_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_170_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_170_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String HELD_AT_TEXT = "2026-12-14T15:00:00";
  private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 12, 14, 15, 0);
  private static final String KEEP = "デイリースクラムを15分以内に終えられた";
  private static final String PROBLEM = "レビュー待ちのプルリクエストが滞留した";
  private static final String TRY = "レビュー担当を毎朝決める";
  private static final int PARTICIPANT_COUNT = 6;

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private RetrospectiveRepository retrospectiveRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_700_000L;

  private SnowflakeId sprintId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createSprint(createProductWithTeam(), null);
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product = createProduct();
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("ADレトロ統合テスト用チーム")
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
            .name("ADレトロ統合テスト用プロダクト")
            .description("UC-AD-017")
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

  private static String body(
      SnowflakeId actorId,
      @Nullable String keep,
      @Nullable String problem,
      @Nullable String tryItem,
      @Nullable Integer participantCount) {
    StringBuilder json =
        new StringBuilder(
            "{\"actorEmployeeId\":\"%d\",\"heldAt\":\"%s\"".formatted(actorId.value(), HELD_AT_TEXT));
    if (keep != null) {
      json.append(",\"keep\":\"%s\"".formatted(keep));
    }
    if (problem != null) {
      json.append(",\"problem\":\"%s\"".formatted(problem));
    }
    if (tryItem != null) {
      json.append(",\"try\":\"%s\"".formatted(tryItem));
    }
    if (participantCount != null) {
      json.append(",\"participantCount\":%d".formatted(participantCount));
    }
    return json.append("}").toString();
  }

  private static String validBody(SnowflakeId actorId) {
    return body(actorId, KEEP, PROBLEM, TRY, PARTICIPANT_COUNT);
  }

  private MvcResult post(SnowflakeId targetSprintId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/sprints/" + targetSprintId.value() + "/retrospective")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(String body) throws Exception {
    return post(sprintId, body);
  }

  /**
   * 対象スプリントのレトロスペクティブの行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * スプリント ID で行を特定する。
   */
  private Map<String, Object> rowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT sprint_id, held_at, keep_item, problem_item, try_item, participant_count, status,"
            + " created_by, version, created_at, updated_at"
            + " FROM undecided_ag.retrospectives WHERE sprint_id = ?",
        sprintId.value());
  }

  private long countInDb(SnowflakeId targetSprintId) {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.retrospectives WHERE sprint_id = ?",
            Long.class,
            targetSprintId.value()));
  }

  private long countInDb() {
    return countInDb(sprintId);
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static LocalDateTime dateTime(Map<String, Object> row, String column) {
    return ((Timestamp) Objects.requireNonNull(row.get(column))).toLocalDateTime();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private void assertNotRecorded(SnowflakeId targetSprintId) {
    assertThat(countInDb(targetSprintId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー3〜5、後置条件） ----

  @Test
  @DisplayName("SMが記録したとき、201で記録済のレトロスペクティブを返し、retrospectivesに入力内容・記録済・作成者SM・version 0の行が1件登録される")
  void shouldRecordRowByScrumMaster() throws Exception {
    MvcResult result = post(validBody(SM_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.sprintId"))
        .isEqualTo(String.valueOf(sprintId.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("RECORDED");
    assertThat(JsonPath.<Object>read(json, "$.try")).isEqualTo(TRY);

    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(dateTime(row, "held_at")).isEqualTo(HELD_AT);
    assertThat(row.get("keep_item")).isEqualTo(KEEP);
    assertThat(row.get("problem_item")).isEqualTo(PROBLEM);
    assertThat(row.get("try_item")).isEqualTo(TRY);
    assertThat(number(row, "participant_count")).isEqualTo(PARTICIPANT_COUNT);
    assertThat(row.get("status")).isEqualTo("RECORDED");
    assertThat(number(row, "created_by")).isEqualTo(SM_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
  }

  @Test
  @DisplayName("記録したとき、RetrospectiveRecorded（EVT-AD-011）が1回発行され、応答のID・スプリントID・開催日時・Keep・Problem・Try・作成者SMを持つ（後置条件）")
  void shouldPublishRetrospectiveRecordedOnce() throws Exception {
    MvcResult result = post(validBody(SM_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    RetrospectiveRecorded event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.retrospectiveId().value())).isEqualTo(responseId);
    assertThat(event.sprintId()).isEqualTo(sprintId);
    assertThat(event.heldAt()).isEqualTo(HELD_AT);
    assertThat(event.keep()).isEqualTo(KEEP);
    assertThat(event.problem()).isEqualTo(PROBLEM);
    assertThat(event.tryItem()).isEqualTo(TRY);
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
  @DisplayName("Tryだけを入力したとき、201で記録され、Keep・Problem・参加者数の列はNULLになる（R1・R2、任意項目）")
  void shouldRecordOnlyTry() throws Exception {
    MvcResult result = post(body(SM_ID, null, null, TRY, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("keep_item")).isNull();
    assertThat(row.get("problem_item")).isNull();
    assertThat(row.get("try_item")).isEqualTo(TRY);
    assertThat(row.get("participant_count")).isNull();
  }

  @Test
  @DisplayName("空白だけのKeep・Problemは、NULLとして保存される（空白をそのまま保存しない）")
  void shouldStoreNullForBlankItems() throws Exception {
    MvcResult result = post(body(SM_ID, "   ", " ", TRY, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("keep_item")).isNull();
    assertThat(row.get("problem_item")).isNull();
  }

  @Test
  @DisplayName("Keep・Problem・Tryがそれぞれ最大文字数ちょうどのとき、201で記録され、そのまま保存される（UC 制約2、ADR-002）")
  void shouldStoreMaxLengthItems() throws Exception {
    String keep = "あ".repeat(Retrospective.KEEP_MAX_LENGTH);
    String problem = "い".repeat(Retrospective.PROBLEM_MAX_LENGTH);
    String tryItem = "う".repeat(Retrospective.TRY_MAX_LENGTH);

    MvcResult result = post(body(SM_ID, keep, problem, tryItem, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("keep_item")).isEqualTo(keep);
    assertThat(row.get("problem_item")).isEqualTo(problem);
    assertThat(row.get("try_item")).isEqualTo(tryItem);
  }

  // ---- 入力エラー（代替フロー3a・制約1・制約2） ----

  @Test
  @DisplayName("Keep・Problem・Tryがすべて空白だけのとき、400となり行は登録されずイベントも発行されない（制約1、R1）")
  void shouldRejectAllBlankReflection() throws Exception {
    MvcResult result = post(body(SM_ID, " ", "  ", "   ", PARTICIPANT_COUNT));

    assertProblem(result, 400);
    assertNotRecorded(sprintId);
  }

  @Test
  @DisplayName("Keep・Problem・Tryをすべて省略したとき、400となり行は登録されずイベントも発行されない（制約1、R1）")
  void shouldRejectMissingReflection() throws Exception {
    MvcResult result = post(body(SM_ID, null, null, null, PARTICIPANT_COUNT));

    assertProblem(result, 400);
    assertNotRecorded(sprintId);
  }

  @Test
  @DisplayName("Tryが最大文字数を1文字超えるとき、400となり行は登録されずイベントも発行されない（制約2）")
  void shouldRejectTooLongTry() throws Exception {
    String over = "う".repeat(Retrospective.TRY_MAX_LENGTH + 1);

    MvcResult result = post(body(SM_ID, KEEP, null, over, null));

    assertProblem(result, 400);
    assertNotRecorded(sprintId);
  }

  // ---- 権限（ACT-03・ACT-04 のみ、BUC-AD-08） ----

  @Test
  @DisplayName("PO（SMでも開発者でもない）が記録したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectProductOwner() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertProblem(result, 403);
    assertNotRecorded(sprintId);
  }

  @Test
  @DisplayName("チーム外の従業員が記録したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    MvcResult result = post(validBody(OUTSIDER_ID));

    assertProblem(result, 403);
    assertNotRecorded(sprintId);
  }

  @Test
  @DisplayName("チームのないプロダクトのスプリントでは、403となり行は登録されずイベントも発行されない")
  void shouldRejectWhenProductHasNoTeam() throws Exception {
    SnowflakeId teamlessSprintId = createSprint(createProduct().getId(), null);

    MvcResult result = post(teamlessSprintId, validBody(SM_ID));

    assertProblem(result, 403);
    assertNotRecorded(teamlessSprintId);
  }

  // ---- 前置条件（スプリントが既に存在すること） ----

  @Test
  @DisplayName("存在しないスプリントIDに記録したとき、404となり行は登録されずイベントも発行されない")
  void shouldReturnNotFoundForMissingSprint() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = post(missingId, validBody(SM_ID));

    assertProblem(result, 404);
    assertNotRecorded(missingId);
  }

  @Test
  @DisplayName("論理削除済みのスプリントに記録したとき、404となり行は登録されずイベントも発行されない")
  void shouldReturnNotFoundForDeletedSprint() throws Exception {
    SnowflakeId deletedSprintId = createSprint(createProductWithTeam(), CREATED_AT);

    MvcResult result = post(deletedSprintId, validBody(SM_ID));

    assertProblem(result, 404);
    assertNotRecorded(deletedSprintId);
  }

  // ---- 単一性（INF-AD-08: 1つのSprintにレトロスペクティブは1つ） ----

  @Test
  @DisplayName("同じスプリントに2回目の記録をしたとき、409となり、行は1件のまま最初の内容が残り、イベントは最初の1回だけ")
  void shouldRejectSecondRetrospectiveForSameSprint() throws Exception {
    post(validBody(SM_ID));

    MvcResult second = post(body(DEVELOPER_ID, "別のKeep", null, null, null));

    assertProblem(second, 409);
    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("keep_item")).isEqualTo(KEEP);
    assertThat(number(row, "created_by")).isEqualTo(SM_ID.value());
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("事前の存在確認をすり抜けて同じスプリントに2件目を保存しようとしても、一意制約で拒否される（同時の記録への備え）")
  void shouldRejectSecondRowByUniqueConstraint() {
    retrospectiveRepository.saveAndFlush(
        Retrospective.record(
            SnowflakeId.of(nextId++),
            sprintId,
            HELD_AT,
            KEEP,
            null,
            null,
            null,
            SM_ID,
            CREATED_AT));

    assertThatThrownBy(
            () ->
                retrospectiveRepository.saveAndFlush(
                    Retrospective.record(
                        SnowflakeId.of(nextId++),
                        sprintId,
                        HELD_AT,
                        "別のKeep",
                        null,
                        null,
                        null,
                        DEVELOPER_ID,
                        CREATED_AT)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
