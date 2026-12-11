package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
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
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRecorded;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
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
 * ステークホルダーフィードバック記録（UC-SR-007）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、記録 API から権限の検証ポート（productDiscovery 側）、
 * sprint_review_feedbacks と関連・添付のテーブルへの保存、EVT-SR-007 の受信までを通して確かめる。
 *
 * <p>開催中（IN_PROGRESS）へ遷移させる API はまだないため、開催中の状態は DB の status を直接更新して作る。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  RecordReviewFeedbackMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("ステークホルダーフィードバック記録の統合テスト（UC-SR-007）")
class RecordReviewFeedbackMediumTest {

  static final List<ReviewFeedbackRecorded> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReviewFeedbackRecordedRecorder reviewFeedbackRecordedRecorder() {
      return new ReviewFeedbackRecordedRecorder();
    }
  }

  static class ReviewFeedbackRecordedRecorder {
    @EventListener
    void on(ReviewFeedbackRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(960_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(960_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(960_003L);
  // チーム外の従業員。Review 参加者に STAKEHOLDER として登録する
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(960_009L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String CONTENT = "検索結果の並び順を関連度順にしてほしい";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private RegisterReviewParticipantsCommandService registerReviewParticipantsCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private SprintReviewRepository sprintReviewRepository;
  @Autowired private ReviewFeedbackRepository reviewFeedbackRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 970_000L;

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
                .name("SRフィードバック統合テスト用プロダクト")
                .description("UC-SR-007")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SRフィードバック統合テスト用チーム")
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

  /** Sprint Review を開始し、Scrum Team 全員とチーム外のステークホルダー（従業員）を参加者に登録する。 */
  private void startReviewWithParticipants() {
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
    registerReviewParticipantsCommandService.execute(
        new RegisterReviewParticipantsCommand(
            sprintId,
            PO_ID,
            List.of(
                new RegisterReviewParticipantsCommand.Participant(
                    PO_ID, "山田 PO", ReviewParticipantRole.PRODUCT_OWNER),
                new RegisterReviewParticipantsCommand.Participant(
                    SM_ID, "佐藤 SM", ReviewParticipantRole.SCRUM_MASTER),
                new RegisterReviewParticipantsCommand.Participant(
                    DEVELOPER_ID, "鈴木 開発者", ReviewParticipantRole.DEVELOPER),
                new RegisterReviewParticipantsCommand.Participant(
                    STAKEHOLDER_ID, "顧客 花子", ReviewParticipantRole.STAKEHOLDER))));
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

  private void givenInProgressReview() {
    startReviewWithParticipants();
    setReviewStatus("IN_PROGRESS");
  }

  private static String fullBody(SnowflakeId actorId) {
    return """
        {"actorEmployeeId":"%d",
         "content":"%s",
         "speaker":"顧客 花子",
         "supplement":"次のSprintで検討",
         "relatedItems":[
           {"type":"STORY","itemId":"3001"},
           {"type":"FEATURE","itemId":"3101"},
           {"type":"EPIC","itemId":"3201"}],
         "attachments":["https://example.com/slides.pdf","/shared/review/memo.txt"]}
        """
        .formatted(actorId.value(), CONTENT);
  }

  private static String requiredOnlyBody(SnowflakeId actorId) {
    return """
        {"actorEmployeeId":"%d","content":"%s","speaker":"顧客 花子"}
        """
        .formatted(actorId.value(), CONTENT);
  }

  private MvcResult postFeedback(String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/sprints/" + sprintId.value() + "/sprint-review/feedbacks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  /**
   * 保存した Sprint Review の ID。テストのスキーマは Hibernate が生成し、{@code @Id} の SnowflakeId 列は JdbcTemplate で数値として
   * 読めないため、リポジトリから読む。
   */
  private long reviewId() {
    return Objects.requireNonNull(
        sprintReviewRepository.findBySprintId(sprintId).orElseThrow().getId().value());
  }

  private List<Map<String, Object>> feedbacksInDb() {
    return jdbcTemplate.queryForList(
        "SELECT content, speaker, supplement, recorded_by, recorded_at"
            + " FROM undecided_ag.sprint_review_feedbacks WHERE sprint_review_id = ?"
            + " ORDER BY recorded_at",
        reviewId());
  }

  private List<Map<String, Object>> relatedItemsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT i.item_type, i.item_id FROM undecided_ag.sprint_review_feedback_related_items i"
            + " JOIN undecided_ag.sprint_review_feedbacks f ON f.id = i.feedback_id"
            + " WHERE f.sprint_review_id = ? ORDER BY i.item_order",
        reviewId());
  }

  private List<String> attachmentsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT a.location FROM undecided_ag.sprint_review_feedback_attachments a"
            + " JOIN undecided_ag.sprint_review_feedbacks f ON f.id = a.feedback_id"
            + " WHERE f.sprint_review_id = ? ORDER BY a.attachment_order",
        String.class,
        reviewId());
  }

  private static SnowflakeId responseId(MvcResult result) throws Exception {
    return SnowflakeId.of(
        Long.parseLong(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.id")));
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("POが開催中のReviewに記録したとき、200で返したフィードバックがSprint Reviewに紐付けてsprint_review_feedbacksに保存される（後置条件1・2）")
  void shouldPersistFeedbackLinkedToSprintReview() throws Exception {
    givenInProgressReview();

    MvcResult result = postFeedback(fullBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> rows = feedbacksInDb();
    assertThat(rows).hasSize(1);
    Map<String, Object> row = rows.get(0);
    assertThat(row.get("content")).isEqualTo(CONTENT);
    assertThat(row.get("speaker")).isEqualTo("顧客 花子");
    assertThat(row.get("supplement")).isEqualTo("次のSprintで検討");
    assertThat(((Number) row.get("recorded_by")).longValue()).isEqualTo(PO_ID.value());
    assertThat(row.get("recorded_at")).isNotNull();
    // 応答の ID で DB から読み直せる（応答が保存した行を指している）
    entityManager.clear();
    assertThat(reviewFeedbackRepository.findById(responseId(result)))
        .hasValueSatisfying(
            feedback ->
                assertThat(feedback.getSprintReviewId()).isEqualTo(SnowflakeId.of(reviewId())));
  }

  @Test
  @DisplayName("Story・Feature・Epicを関連付け、添付資料を指定したとき、関連と添付が指定順で別テーブルに保存される（基本フロー4・5、制約2）")
  void shouldPersistRelatedItemsAndAttachmentsInOrder() throws Exception {
    givenInProgressReview();

    postFeedback(fullBody(SM_ID));

    List<Map<String, Object>> related = relatedItemsInDb();
    assertThat(related).extracting(r -> r.get("item_type")).containsExactly("STORY", "FEATURE", "EPIC");
    assertThat(related)
        .extracting(r -> ((Number) r.get("item_id")).longValue())
        .containsExactly(3001L, 3101L, 3201L);
    assertThat(attachmentsInDb())
        .containsExactly("https://example.com/slides.pdf", "/shared/review/memo.txt");
  }

  @Test
  @DisplayName("関連・添付・補足を省略したとき、フィードバックだけが保存され関連・添付の行はない（代替フロー4a・5a、制約1）")
  void shouldPersistFeedbackWithoutOptionalValues() throws Exception {
    givenInProgressReview();

    MvcResult result = postFeedback(requiredOnlyBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> rows = feedbacksInDb();
    assertThat(rows).hasSize(1);
    assertThat(rows.get(0).get("supplement")).isNull();
    assertThat(relatedItemsInDb()).isEmpty();
    assertThat(attachmentsInDb()).isEmpty();
  }

  @Test
  @DisplayName("同じReviewに2回記録したとき、2件のフィードバックとして別々の行に保存される")
  void shouldKeepEachFeedbackAsSeparateRow() throws Exception {
    givenInProgressReview();

    postFeedback(requiredOnlyBody(PO_ID));
    postFeedback(fullBody(SM_ID));

    assertThat(feedbacksInDb())
        .extracting(r -> ((Number) r.get("recorded_by")).longValue())
        .containsExactlyInAnyOrder(PO_ID.value(), SM_ID.value());
  }

  @Test
  @DisplayName("STAKEHOLDERとして参加者登録された従業員が記録したとき、200で保存される（関連アクター ACT-05）")
  void shouldAllowStakeholderParticipant() throws Exception {
    givenInProgressReview();

    MvcResult result = postFeedback(requiredOnlyBody(STAKEHOLDER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(feedbacksInDb())
        .extracting(r -> ((Number) r.get("recorded_by")).longValue())
        .containsExactly(STAKEHOLDER_ID.value());
  }

  @Test
  @DisplayName("記録したとき、ReviewFeedbackRecorded（EVT-SR-007）が1回受信され、feedbackIdは保存した行のIDと一致する（後置条件3）")
  void shouldPublishReviewFeedbackRecorded() throws Exception {
    givenInProgressReview();

    MvcResult result = postFeedback(fullBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ReviewFeedbackRecorded event = RECORDED_EVENTS.get(0);
    assertThat(event.feedbackId()).isEqualTo(responseId(result));
    assertThat(reviewFeedbackRepository.findById(event.feedbackId())).isPresent();
    assertThat(event.sprintReviewId()).isEqualTo(SnowflakeId.of(reviewId()));
    assertThat(event.sprintId()).isEqualTo(sprintId);
    assertThat(event.content()).isEqualTo(CONTENT);
    assertThat(event.speaker()).isEqualTo("顧客 花子");
    assertThat(event.recordedBy()).isEqualTo(PO_ID);
    assertThat(event.relatedItems())
        .containsExactly(
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L)),
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.FEATURE, SnowflakeId.of(3101L)),
            new ReviewFeedbackRelatedItem(
                ReviewFeedbackRelatedItemType.EPIC, SnowflakeId.of(3201L)));
  }

  // ---- 拒否 ----

  @Test
  @DisplayName("チームの開発者が記録したとき、403となり、フィードバックとイベントは増えない")
  void shouldRejectDeveloper() throws Exception {
    givenInProgressReview();

    MvcResult result = postFeedback(fullBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(feedbacksInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("準備完了（開催中でない）のReviewに記録したとき、409となり、フィードバックとイベントは増えない（前置条件「実施中」）")
  void shouldRejectWhenNotInProgress() throws Exception {
    startReviewWithParticipants();
    setReviewStatus("PREPARED");

    MvcResult result = postFeedback(fullBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(feedbacksInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintに記録したとき、404となる")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    MvcResult result = postFeedback(fullBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("発言者を省略したとき、400となり、フィードバックとイベントは増えない（制約3）")
  void shouldRejectMissingSpeaker() throws Exception {
    givenInProgressReview();

    MvcResult result =
        postFeedback(
            """
            {"actorEmployeeId":"%d","content":"%s"}
            """
                .formatted(PO_ID.value(), CONTENT));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(feedbacksInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
