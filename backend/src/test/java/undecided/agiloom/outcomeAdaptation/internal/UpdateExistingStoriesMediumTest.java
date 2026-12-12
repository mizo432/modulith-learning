package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryUpdated;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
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
 * 既存Storyの更新（UC-SR-011）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、対応方針の決定 API で MODIFY_STORY に決めたフィードバックに対して、更新 API から PO の
 * 判定ポート（productDiscovery 側）、sprint_review_story_changes への保存、EVT-SR-011 の受信までを通して確かめる。
 * requirementBacklog のバックログ項目（backlog_items）には書き込まないことも確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, UpdateExistingStoriesMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("既存Storyの更新の統合テスト（UC-SR-011）")
class UpdateExistingStoriesMediumTest {

  static final List<ExistingStoryUpdated> UPDATED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ExistingStoryUpdatedRecorder existingStoryUpdatedRecorder() {
      return new ExistingStoryUpdatedRecorder();
    }
  }

  static class ExistingStoryUpdatedRecorder {
    @EventListener
    void on(ExistingStoryUpdated event) {
      UPDATED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(982_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(982_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(982_003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(982_009L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final String REASON = "既存の Story の受入条件を見直すため";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private ReviewFeedbackRepository reviewFeedbackRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 992_000L;

  private SnowflakeId sprintId;

  @BeforeEach
  void setUp() {
    UPDATED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SR既存Story更新統合テスト用プロダクト")
                .description("UC-SR-011")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR既存Story更新統合テスト用チーム")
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

  /** 対象 Sprint の Sprint Review を開始し、その ID を返す。 */
  private SnowflakeId startReview(SnowflakeId targetSprintId) {
    return startSprintReviewCommandService.execute(
        new StartSprintReviewCommand(targetSprintId, PO_ID));
  }

  /** Sprint Review にフィードバックを記録する（記録の API は開催中の状態が必要なため、リポジトリで保存する）。 */
  private SnowflakeId recordFeedback(SnowflakeId sprintReviewId, String content) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    reviewFeedbackRepository.save(
        ReviewFeedback.record(
            id,
            sprintReviewId,
            content,
            "顧客 花子",
            null,
            List.of(),
            List.of(),
            STAKEHOLDER_ID,
            RECORDED_AT));
    entityManager.flush();
    return id;
  }

  /** 対応方針の決定 API で、フィードバックの対応方針を決める。 */
  private void decide(SnowflakeId targetSprintId, SnowflakeId feedbackId, String disposition)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/sprints/"
                            + targetSprintId.value()
                            + "/sprint-review/feedbacks/"
                            + feedbackId.value()
                            + "/disposition")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"actorEmployeeId\":\""
                            + PO_ID.value()
                            + "\",\"disposition\":\""
                            + disposition
                            + "\",\"reason\":\""
                            + REASON
                            + "\"}"))
            .andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    entityManager.flush();
  }

  /** MODIFY_STORY に決めたフィードバックを、対象 Sprint の Sprint Review に用意する。 */
  private SnowflakeId modifyStoryFeedback() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "検索結果の並び順を関連度順にしてほしい");
    decide(sprintId, feedbackId, "MODIFY_STORY");
    return feedbackId;
  }

  private static String change(String itemType, long itemId, String content) {
    return "{\"itemType\":\""
        + itemType
        + "\",\"itemId\":\""
        + itemId
        + "\",\"changeContent\":\""
        + content
        + "\"}";
  }

  private static String body(SnowflakeId actorId, String... changes) {
    return "{\"actorEmployeeId\":\""
        + actorId.value()
        + "\",\"changes\":["
        + String.join(",", changes)
        + "]}";
  }

  private MvcResult postStoryChanges(SnowflakeId feedbackId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/sprints/"
                            + sprintId.value()
                            + "/sprint-review/feedbacks/"
                            + feedbackId.value()
                            + "/story-changes")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  /** フィードバックに対する変更記録の行（feedback_id は {@code @Id} でないため数値で照会できる）。 */
  private List<Map<String, Object>> changeRows(SnowflakeId feedbackId) {
    return jdbcTemplate.queryForList(
        "SELECT item_type, item_id, change_content, changed_by, changed_at"
            + " FROM undecided_ag.sprint_review_story_changes WHERE feedback_id = ?",
        feedbackId.value());
  }

  private int backlogItemCount() {
    Integer count =
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM undecided_ag.backlog_items", Integer.class);
    return count == null ? 0 : count;
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  // ---- 記録（POST） ----

  @Test
  @DisplayName("POがMODIFY_STORYのフィードバックにStory・Feature・Epicの変更を送ったとき、200で指定した順に変更を返し、DBには項目ごとの行がコード値で保存され、backlog_itemsは変わらない（基本フロー3〜9、代替フロー3a）")
  void shouldPersistChangesWithoutWritingBacklog() throws Exception {
    SnowflakeId feedbackId = modifyStoryFeedback();
    int backlogItemsBefore = backlogItemCount();

    MvcResult result =
        postStoryChanges(
            feedbackId,
            body(
                PO_ID,
                change("STORY", 3001L, "受入条件に並び順を追加する"),
                change("FEATURE", 4001L, "検索条件の保存を範囲に含める"),
                change("EPIC", 5001L, "Epic の説明に検索体験の改善を追記する")));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].itemType"))
        .containsExactly("STORY", "FEATURE", "EPIC");
    assertThat(JsonPath.<List<String>>read(json, "$[*].itemId"))
        .containsExactly("3001", "4001", "5001");
    assertThat(JsonPath.<List<String>>read(json, "$[*].feedbackId"))
        .containsOnly(String.valueOf(feedbackId.value()));
    assertThat(JsonPath.<List<String>>read(json, "$[*].changedBy"))
        .containsOnly(String.valueOf(PO_ID.value()));
    assertThat(JsonPath.<List<String>>read(json, "$[*].id")).doesNotHaveDuplicates().hasSize(3);
    // 日本語ラベルではなくコード値で保存し、対象項目は ID だけで持つ（ADR-003、他モジュールへ書き込まない）
    assertThat(changeRows(feedbackId))
        .extracting(
            row -> row.get("item_type"),
            row -> ((Number) row.get("item_id")).longValue(),
            row -> row.get("change_content"),
            row -> ((Number) row.get("changed_by")).longValue())
        .containsExactlyInAnyOrder(
            tuple("STORY", 3001L, "受入条件に並び順を追加する", PO_ID.value()),
            tuple("FEATURE", 4001L, "検索条件の保存を範囲に含める", PO_ID.value()),
            tuple("EPIC", 5001L, "Epic の説明に検索体験の改善を追記する", PO_ID.value()));
    assertThat(changeRows(feedbackId)).allSatisfy(row -> assertThat(row.get("changed_at")).isNotNull());
    assertThat(backlogItemCount()).isEqualTo(backlogItemsBefore);
  }

  @Test
  @DisplayName("同じ項目を再び変更したとき、前の行を上書きせず新しい行を追加し、変更履歴として両方が残る（制約2 変更履歴）")
  void shouldKeepHistoryOfRepeatedChanges() throws Exception {
    SnowflakeId feedbackId = modifyStoryFeedback();

    postStoryChanges(feedbackId, body(PO_ID, change("STORY", 3001L, "1回目の変更")));
    MvcResult second = postStoryChanges(feedbackId, body(PO_ID, change("STORY", 3001L, "2回目の変更")));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    assertThat(changeRows(feedbackId))
        .extracting(row -> row.get("change_content"))
        .containsExactlyInAnyOrder("1回目の変更", "2回目の変更");
  }

  @Test
  @DisplayName("変更を記録したとき、項目ごとにExistingStoryUpdated（EVT-SR-011）が受信され、変更ID・フィードバック・Review・Sprint・種別・項目ID・変更内容・変更者を持つ（後置条件）")
  void shouldPublishExistingStoryUpdatedPerItem() throws Exception {
    SnowflakeId feedbackId = modifyStoryFeedback();

    MvcResult result =
        postStoryChanges(
            feedbackId,
            body(
                PO_ID,
                change("STORY", 3001L, "受入条件に並び順を追加する"),
                change("FEATURE", 4001L, "検索条件の保存を範囲に含める")));

    List<String> responseIds =
        JsonPath.read(result.getResponse().getContentAsString(), "$[*].id");
    assertThat(UPDATED_EVENTS)
        .extracting(
            event -> String.valueOf(event.changeId().value()),
            ExistingStoryUpdated::itemType,
            event -> event.itemId().value(),
            ExistingStoryUpdated::changeContent)
        .containsExactlyInAnyOrder(
            tuple(
                responseIds.get(0),
                ReviewFeedbackRelatedItemType.STORY,
                3001L,
                "受入条件に並び順を追加する"),
            tuple(
                responseIds.get(1),
                ReviewFeedbackRelatedItemType.FEATURE,
                4001L,
                "検索条件の保存を範囲に含める"));
    SnowflakeId reviewId = reviewFeedbackRepository.findById(feedbackId).orElseThrow().getSprintReviewId();
    assertThat(UPDATED_EVENTS)
        .allSatisfy(
            event -> {
              assertThat(event.feedbackId()).isEqualTo(feedbackId);
              assertThat(event.sprintReviewId()).isEqualTo(reviewId);
              assertThat(event.sprintId()).isEqualTo(sprintId);
              assertThat(event.changedBy()).isEqualTo(PO_ID);
              assertThat(event.changedAt()).isNotNull();
            });
  }

  // ---- 拒否 ----

  @Test
  @DisplayName("対応方針がADD_BACKLOGのフィードバックのとき、409のProblem Detailsとなり、変更は保存されずイベントも発行されない（前置条件2）")
  void shouldRejectFeedbackNotModifyStory() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "新しい機能がほしい");
    decide(sprintId, feedbackId, "ADD_BACKLOG");

    MvcResult result = postStoryChanges(feedbackId, body(PO_ID, change("STORY", 3001L, "変更")));

    assertProblem(result, 409);
    assertThat(changeRows(feedbackId)).isEmpty();
    assertThat(UPDATED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("チームのSMが送ったとき、403のProblem Detailsとなり、変更は保存されずイベントも発行されない（制約3 POのみ）")
  void shouldRejectScrumMaster() throws Exception {
    SnowflakeId feedbackId = modifyStoryFeedback();

    MvcResult result = postStoryChanges(feedbackId, body(SM_ID, change("STORY", 3001L, "変更")));

    assertProblem(result, 403);
    assertThat(changeRows(feedbackId)).isEmpty();
    assertThat(UPDATED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別のSprintのSprint ReviewでMODIFY_STORYに決めたフィードバックを指定したとき、404のProblem Detailsとなり、変更は保存されない")
  void shouldRejectFeedbackOfOtherSprintReview() throws Exception {
    startReview(sprintId);
    SnowflakeId otherSprintId = createCompletedSprint();
    SnowflakeId otherReviewId = startReview(otherSprintId);
    SnowflakeId otherFeedback = recordFeedback(otherReviewId, "別Sprintの要望");
    decide(otherSprintId, otherFeedback, "MODIFY_STORY");

    MvcResult result = postStoryChanges(otherFeedback, body(PO_ID, change("STORY", 3001L, "変更")));

    assertProblem(result, 404);
    assertThat(changeRows(otherFeedback)).isEmpty();
    assertThat(UPDATED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("一括更新の一部の変更内容が空白のとき、400のProblem Detailsとなり、他の項目も含めて変更は保存されない")
  void shouldRejectPartiallyInvalidBatch() throws Exception {
    SnowflakeId feedbackId = modifyStoryFeedback();

    MvcResult result =
        postStoryChanges(
            feedbackId,
            body(PO_ID, change("STORY", 3001L, "受入条件に並び順を追加する"), change("FEATURE", 4001L, " ")));

    assertProblem(result, 400);
    assertThat(changeRows(feedbackId)).isEmpty();
    assertThat(UPDATED_EVENTS).isEmpty();
  }
}
