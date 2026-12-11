package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.HashMap;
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
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgenda;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaSet;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaType;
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
 * Review議題設定（UC-SR-004）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、議題設定 API から権限ポートの実装（productDiscovery 側）、
 * 議題テーブル（sprint_review_agenda_items）への保存、同じ Review での再設定（代替フロー3a）、参照 API、
 * EVT-SR-004 の受信までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, SetReviewAgendaMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Review議題設定の統合テスト（UC-SR-004）")
class SetReviewAgendaMediumTest {

  static final List<ReviewAgendaSet> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReviewAgendaSetRecorder reviewAgendaSetRecorder() {
      return new ReviewAgendaSetRecorder();
    }
  }

  static class ReviewAgendaSetRecorder {
    @EventListener
    void on(ReviewAgendaSet event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(960_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(960_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(960_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String GOAL = "Sprint Goalの確認";
  private static final String DEMO = "成果デモ";
  private static final String FEEDBACK = "フィードバック";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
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
                .name("SR議題統合テスト用プロダクト")
                .description("UC-SR-004")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR議題統合テスト用チーム")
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

  private void startReview() {
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
  }

  /** 議題を [区分, 議題名, 説明] の並び順で並べた本文を作る。説明が null の要素は説明を省略する。 */
  private static String body(SnowflakeId actorId, String[]... items) {
    StringBuilder json = new StringBuilder();
    for (String[] item : items) {
      if (!json.isEmpty()) {
        json.append(',');
      }
      json.append("{\"agendaType\":\"")
          .append(item[0])
          .append("\",\"title\":\"")
          .append(item[1])
          .append('"');
      if (item[2] != null) {
        json.append(",\"description\":\"").append(item[2]).append('"');
      }
      json.append('}');
    }
    return "{\"actorEmployeeId\":\"%s\",\"agendaItems\":[%s]}"
        .formatted(actorId.value(), json);
  }

  private static String[] goal(String description) {
    return new String[] {"SPRINT_GOAL_CHECK", GOAL, description};
  }

  private static String[] demo() {
    return new String[] {"INCREMENT_DEMO", DEMO, null};
  }

  private static String[] other(String title, String description) {
    return new String[] {"OTHER", title, description};
  }

  private String validBody(SnowflakeId actorId) {
    return body(actorId, goal("ゴールの達成度"), demo(), other(FEEDBACK, "意見交換"));
  }

  private MvcResult putAgenda(String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/sprints/" + sprintId.value() + "/sprint-review/agenda")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult getReview() throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/sprints/" + sprintId.value() + "/sprint-review"))
        .andReturn();
  }

  /** JdbcTemplate は Hibernate の未反映の更新を見ないため反映し、1次キャッシュも捨てて別リクエストを再現する。 */
  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private List<Map<String, Object>> agendaRows() {
    return jdbcTemplate.queryForList(
        "SELECT a.agenda_type, a.title, a.display_order, a.description, a.created_at"
            + " FROM undecided_ag.sprint_review_agenda_items a"
            + " JOIN undecided_ag.sprint_reviews r ON a.sprint_review_id = r.id"
            + " WHERE r.sprint_id = ? ORDER BY a.display_order",
        sprintId.value());
  }

  /**
   * DB から読み直した議題の ID を議題名ごとに返す。テストのスキーマは Hibernate が生成し、{@code @Id} の SnowflakeId 列は
   * JdbcTemplate で数値として読めないため、参照 API の応答（ID は文字列）で読む。
   */
  private Map<String, String> persistedIdsByTitle() throws Exception {
    flushAndClear();
    String json = getReview().getResponse().getContentAsString();
    List<String> titles = JsonPath.read(json, "$.agendaItems[*].title");
    List<String> ids = JsonPath.read(json, "$.agendaItems[*].id");
    Map<String, String> idsByTitle = new HashMap<>();
    for (int i = 0; i < titles.size(); i++) {
      idsByTitle.put(titles.get(i), ids.get(i));
    }
    return idsByTitle;
  }

  private static Map<String, Object> rowTitled(List<Map<String, Object>> rows, String title) {
    return rows.stream().filter(row -> title.equals(row.get("title"))).findFirst().orElseThrow();
  }

  @Test
  @DisplayName("POが議題を設定したとき、200となり、議題が一覧の並び順で区分・説明・作成日時とともにDBに保存される（後置条件1）")
  void shouldPersistAgenda() throws Exception {
    startReview();

    MvcResult result = putAgenda(validBody(PO_ID));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> rows = agendaRows();
    assertThat(rows)
        .extracting(
            row -> row.get("agenda_type"),
            row -> row.get("title"),
            row -> ((Number) row.get("display_order")).intValue(),
            row -> row.get("description"))
        .containsExactly(
            tuple("SPRINT_GOAL_CHECK", GOAL, 1, "ゴールの達成度"),
            tuple("INCREMENT_DEMO", DEMO, 2, null),
            tuple("OTHER", FEEDBACK, 3, "意見交換"));
    assertThat(rows).allSatisfy(row -> assertThat(row.get("created_at")).isNotNull());
    // 応答の議題 ID は文字列で、DB から読み直した議題の ID と一致する
    List<String> responseIds =
        JsonPath.read(result.getResponse().getContentAsString(), "$.agendaItems[*].id");
    Map<String, String> persistedIds = persistedIdsByTitle();
    assertThat(responseIds)
        .containsExactly(persistedIds.get(GOAL), persistedIds.get(DEMO), persistedIds.get(FEEDBACK));
  }

  @Test
  @DisplayName("議題を設定した後に参照APIを呼んだとき、DBから読み直した議題が順序の昇順で返る")
  void shouldReturnAgendaFromQueryApi() throws Exception {
    startReview();
    putAgenda(validBody(SM_ID));
    // 1次キャッシュの値ではなく DB から読み直した値を確かめる
    flushAndClear();

    MvcResult result = getReview();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$.agendaItems[*].title"))
        .containsExactly(GOAL, DEMO, FEEDBACK);
    assertThat(JsonPath.<List<String>>read(json, "$.agendaItems[*].agendaType"))
        .containsExactly("SPRINT_GOAL_CHECK", "INCREMENT_DEMO", "OTHER");
    assertThat(JsonPath.<List<Integer>>read(json, "$.agendaItems[*].displayOrder"))
        .containsExactly(1, 2, 3);
  }

  @Test
  @DisplayName("同じReviewで議題の順序を入れ替えて再設定したとき、DBの順序が変わり、議題のIDと作成日時は保たれる（代替フロー3a）")
  void shouldReorderAgendaOfSameReview() throws Exception {
    startReview();
    putAgenda(validBody(PO_ID));
    Map<String, String> idsBefore = persistedIdsByTitle();
    List<Map<String, Object>> before = agendaRows();

    MvcResult result =
        putAgenda(body(PO_ID, other(FEEDBACK, "意見交換"), goal("ゴールの達成度"), demo()));
    Map<String, String> idsAfter = persistedIdsByTitle();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> after = agendaRows();
    assertThat(after)
        .extracting(row -> row.get("title"), row -> ((Number) row.get("display_order")).intValue())
        .containsExactly(tuple(FEEDBACK, 1), tuple(GOAL, 2), tuple(DEMO, 3));
    assertThat(idsAfter).isEqualTo(idsBefore);
    for (String title : List.of(GOAL, DEMO, FEEDBACK)) {
      assertThat(rowTitled(after, title).get("created_at"))
          .isEqualTo(rowTitled(before, title).get("created_at"));
    }
    assertThat(JsonPath.<List<String>>read(getReview().getResponse().getContentAsString(), "$.agendaItems[*].title"))
        .containsExactly(FEEDBACK, GOAL, DEMO);
  }

  @Test
  @DisplayName("再設定の一覧にない議題はDBから削除され、新しい議題名の議題は追加される（一覧全体で設定する）")
  void shouldReplaceAgendaOfSameReview() throws Exception {
    startReview();
    putAgenda(validBody(PO_ID));
    Map<String, String> idsBefore = persistedIdsByTitle();

    MvcResult result =
        putAgenda(body(PO_ID, demo(), goal(null), other("次Sprintへの提案", null)));
    Map<String, String> idsAfter = persistedIdsByTitle();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> after = agendaRows();
    assertThat(after)
        .extracting(
            row -> row.get("title"),
            row -> ((Number) row.get("display_order")).intValue(),
            row -> row.get("description"))
        .containsExactly(tuple(DEMO, 1, null), tuple(GOAL, 2, null), tuple("次Sprintへの提案", 3, null));
    assertThat(idsAfter.get(GOAL)).isEqualTo(idsBefore.get(GOAL));
    assertThat(idsAfter.get(DEMO)).isEqualTo(idsBefore.get(DEMO));
    assertThat(idsAfter.get("次Sprintへの提案")).isNotNull().isNotIn(idsBefore.values());
  }

  @Test
  @DisplayName("議題を設定したとき、議題1件ごとにReviewAgendaSet（EVT-SR-004）が受信され、agendaIdは保存した行のIDと一致する（後置条件2）")
  void shouldPublishReviewAgendaSet() throws Exception {
    startReview();

    putAgenda(validBody(SM_ID));

    Map<String, String> persistedIds = persistedIdsByTitle();
    assertThat(RECORDED_EVENTS)
        .extracting(
            event -> String.valueOf(event.agendaId().value()),
            ReviewAgendaSet::agendaType,
            ReviewAgendaSet::title,
            ReviewAgendaSet::displayOrder)
        .containsExactlyInAnyOrder(
            tuple(persistedIds.get(GOAL), ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1),
            tuple(persistedIds.get(DEMO), ReviewAgendaType.INCREMENT_DEMO, DEMO, 2),
            tuple(persistedIds.get(FEEDBACK), ReviewAgendaType.OTHER, FEEDBACK, 3));
    assertThat(RECORDED_EVENTS)
        .allSatisfy(
            event -> {
              assertThat(event.sprintId()).isEqualTo(sprintId);
              assertThat(event.setBy()).isEqualTo(SM_ID);
            });
  }

  @Test
  @DisplayName("チームの開発者（PO/SMでない）が議題を設定したとき、403となり、議題もイベントも作られない")
  void shouldRejectDeveloper() throws Exception {
    startReview();

    MvcResult result = putAgenda(validBody(DEVELOPER_ID));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(agendaRows()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("成果デモの議題がないとき、400となり、議題もイベントも作られない（制約1）")
  void shouldRejectMissingRequiredAgenda() throws Exception {
    startReview();

    MvcResult result = putAgenda(body(PO_ID, goal(null), other(FEEDBACK, null)));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(agendaRows()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintに議題を設定したとき、404となる（前置条件）")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    MvcResult result = putAgenda(validBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("議題テーブルの議題名・区分の列の長さは、値オブジェクトの定数と一致する（ADR-002）")
  void columnLengthsShouldMatchConstants() {
    assertThat(columnLength("title")).isEqualTo(ReviewAgenda.TITLE_MAX_LENGTH);
    assertThat(columnLength("agenda_type")).isEqualTo(ReviewAgenda.AGENDA_TYPE_MAX_LENGTH);
  }

  private Integer columnLength(String column) {
    return jdbcTemplate.queryForObject(
        "SELECT character_maximum_length FROM information_schema.columns"
            + " WHERE table_schema = 'undecided_ag' AND table_name = 'sprint_review_agenda_items'"
            + " AND column_name = ?",
        Integer.class,
        column);
  }
}
