package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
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
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewEnded;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の終了（UC-SR-013）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、終了 API から権限の検証ポート（productDiscovery 側）、sprint_reviews の状態の更新、
 * EVT-SR-013 の受信、終了後の参照 API までを通して確かめる。
 *
 * <p>開催中（IN_PROGRESS）へ遷移させる API はまだないため、開催中の状態は DB の status を直接更新して作る。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, EndSprintReviewMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Sprint Review終了の統合テスト（UC-SR-013）")
class EndSprintReviewMediumTest {

  static final List<SprintReviewEnded> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    SprintReviewEndedRecorder sprintReviewEndedRecorder() {
      return new SprintReviewEndedRecorder();
    }
  }

  static class SprintReviewEndedRecorder {
    @EventListener
    void on(SprintReviewEnded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(980_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(980_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(980_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private SprintReviewRepository sprintReviewRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 990_000L;

  private SnowflakeId sprintId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SR終了統合テスト用プロダクト")
                .description("UC-SR-013")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR終了統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("山田 PO")
            .smEmployeeId(SM_ID)
            .smName("佐藤 SM")
            .memberEmployeeIds(List.of(PO_ID, SM_ID, DEVELOPER_ID))
            .product(product)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return teamId;
  }

  private SnowflakeId createCompletedSprint() {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(nextId++))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.COMPLETED)
            .teamId(createTeam())
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return id;
  }

  /** Sprint Review の状態を DB で直接設定し、1次キャッシュを捨てて次の読み込みで反映させる。 */
  private void setReviewStatus(String status) {
    entityManager.flush();
    jdbcTemplate.update(
        "UPDATE undecided_ag.sprint_reviews SET status = ? WHERE sprint_id = ?",
        status,
        sprintId.value());
    entityManager.clear();
  }

  private void givenReviewIn(String status) {
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
    setReviewStatus(status);
  }

  private static String body(SnowflakeId actorId) {
    return """
        {"actorEmployeeId":"%d"}
        """
        .formatted(actorId.value());
  }

  private MvcResult postCompletion(String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/sprints/" + sprintId.value() + "/sprint-review/completion")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId.value() + "/sprint-review" + path))
        .andReturn();
  }

  private Map<String, Object> reviewRowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT status, version, updated_at FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
        sprintId.value());
  }

  /**
   * 保存した Sprint Review の ID。テストのスキーマは Hibernate が生成し、{@code @Id} の SnowflakeId 列は JdbcTemplate で数値として
   * 読めないため、リポジトリから読む。
   */
  private SnowflakeId reviewId() {
    return Objects.requireNonNull(sprintReviewRepository.findBySprintId(sprintId).orElseThrow().getId());
  }

  private static LocalDateTime toLocalDateTime(Object value) {
    if (value instanceof Timestamp timestamp) {
      return timestamp.toLocalDateTime();
    }
    return (LocalDateTime) value;
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("POが開催中のReviewを終了したとき、200で完了を返し、sprint_reviewsの状態がCOMPLETEDになりversionが進む（基本フロー6・7、後置条件1）")
  void shouldPersistCompletedStatus() throws Exception {
    givenReviewIn("IN_PROGRESS");
    Map<String, Object> before = reviewRowInDb();

    MvcResult result = postCompletion(body(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("COMPLETED");
    assertThat(JsonPath.<String>read(json, "$.sprintId")).isEqualTo(String.valueOf(sprintId.value()));
    Map<String, Object> after = reviewRowInDb();
    assertThat(after.get("status")).isEqualTo("COMPLETED");
    assertThat(((Number) after.get("version")).longValue())
        .isGreaterThan(((Number) before.get("version")).longValue());
    // 1次キャッシュではなく DB から読み直しても完了である
    entityManager.clear();
    assertThat(sprintReviewRepository.findBySprintId(sprintId).orElseThrow().getStatus().name())
        .isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName("SMが開催中のReviewを終了したときも、200で完了になる（制約1「POまたはSM」）")
  void shouldAllowScrumMaster() throws Exception {
    givenReviewIn("IN_PROGRESS");

    MvcResult result = postCompletion(body(SM_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(reviewRowInDb().get("status")).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName("終了したとき、SprintReviewEnded（EVT-SR-013）が1回受信され、ID・対象Sprint・終了者・終了日時が保存した行と一致する（後置条件3）")
  void shouldPublishSprintReviewEnded() throws Exception {
    givenReviewIn("IN_PROGRESS");

    postCompletion(body(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    SprintReviewEnded event = RECORDED_EVENTS.get(0);
    assertThat(event.sprintReviewId()).isEqualTo(reviewId());
    assertThat(event.sprintId()).isEqualTo(sprintId);
    assertThat(event.endedBy()).isEqualTo(PO_ID);
    // DB の timestamp はマイクロ秒精度のため、終了日時と更新日時の一致は精度の差を許して比べる（同値性は単体テストで確かめる）
    LocalDateTime updatedAt = toLocalDateTime(reviewRowInDb().get("updated_at"));
    assertThat(updatedAt).isAfter(CREATED_AT);
    assertThat(event.endedAt()).isCloseTo(updatedAt, within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("未分類・未評価のフィードバックがあっても、開催中のReviewは終了できる（代替フロー2a「そのまま終了」、状態遷移の妥当性のみが事前条件）")
  void shouldEndEvenWithUnclassifiedFeedback() throws Exception {
    givenReviewIn("IN_PROGRESS");
    MvcResult feedback =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/sprints/" + sprintId.value() + "/sprint-review/feedbacks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"actorEmployeeId":"%d","content":"検索を速くしてほしい","speaker":"顧客 花子"}
                        """
                            .formatted(PO_ID.value())))
            .andReturn();
    assertThat(feedback.getResponse().getStatus()).isEqualTo(200);
    entityManager.flush();

    MvcResult result = postCompletion(body(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(reviewRowInDb().get("status")).isEqualTo("COMPLETED");
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("終了した後も、Sprint Reviewと成果を参照でき、状態は完了（COMPLETED）である（後置条件2、制約2）")
  void shouldRemainReadableAfterEnded() throws Exception {
    givenReviewIn("IN_PROGRESS");
    postCompletion(body(PO_ID));
    entityManager.clear();

    MvcResult review = get("");
    MvcResult outcome = get("/outcome");

    assertThat(review.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<String>read(review.getResponse().getContentAsString(), "$.status"))
        .isEqualTo("COMPLETED");
    assertThat(outcome.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<String>read(outcome.getResponse().getContentAsString(), "$.status"))
        .isEqualTo("COMPLETED");
  }

  // ---- 拒否 ----

  @Test
  @DisplayName("チームの開発者が終了したとき、403となり、状態・versionは変わらず、イベントは発行されない（制約1）")
  void shouldRejectDeveloper() throws Exception {
    givenReviewIn("IN_PROGRESS");
    Map<String, Object> before = reviewRowInDb();

    MvcResult result = postCompletion(body(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> after = reviewRowInDb();
    assertThat(after.get("status")).isEqualTo("IN_PROGRESS");
    assertThat(after.get("version")).isEqualTo(before.get("version"));
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("準備完了（開催中でない）のReviewを終了したとき、409となり、状態・versionは変わらず、イベントは発行されない（前置条件「実施中」、TR-SR-04）")
  void shouldRejectWhenPrepared() throws Exception {
    givenReviewIn("PREPARED");
    Map<String, Object> before = reviewRowInDb();

    MvcResult result = postCompletion(body(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> after = reviewRowInDb();
    assertThat(after.get("status")).isEqualTo("PREPARED");
    assertThat(after.get("version")).isEqualTo(before.get("version"));
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("終了済みのReviewをもう一度終了したとき、409となり、イベントは最初の1回だけである")
  void shouldRejectSecondEnd() throws Exception {
    givenReviewIn("IN_PROGRESS");
    assertThat(postCompletion(body(PO_ID)).getResponse().getStatus()).isEqualTo(200);
    entityManager.clear();

    MvcResult second = postCompletion(body(SM_ID));

    assertThat(second.getResponse().getStatus()).isEqualTo(409);
    assertThat(reviewRowInDb().get("status")).isEqualTo("COMPLETED");
    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).endedBy()).isEqualTo(PO_ID);
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintを終了したとき、404となり、イベントは発行されない")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    MvcResult result = postCompletion(body(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
