package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import java.time.LocalDateTime;
import java.util.List;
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
import org.springframework.dao.OptimisticLockingFailureException;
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
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRegistered;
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
 * Review参加者登録（UC-SR-003）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、登録 API から検証ポートの実装（sprintExecution・productDiscovery 側）、
 * sprint_reviews.attendees（JSON）への保存、参照 API、EVT-SR-003 の受信までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  RegisterReviewParticipantsMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("Review参加者登録の統合テスト（UC-SR-003）")
class RegisterReviewParticipantsMediumTest {

  static final List<ReviewParticipantRegistered> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReviewParticipantRegisteredRecorder reviewParticipantRegisteredRecorder() {
      return new ReviewParticipantRegisteredRecorder();
    }
  }

  static class ReviewParticipantRegisteredRecorder {
    @EventListener
    void on(ReviewParticipantRegistered event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(960_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(960_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(960_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private RegisterReviewParticipantsCommandService registerReviewParticipantsCommandService;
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
                .name("SR参加者登録統合テスト用プロダクト")
                .description("UC-SR-003")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR参加者登録統合テスト用チーム")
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

  private void startReview() {
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
  }

  private static String participant(@Nullable SnowflakeId employeeId, String name, String role) {
    String employee = employeeId == null ? "" : "\"employeeId\":\"" + employeeId.value() + "\",";
    return "{" + employee + "\"name\":\"" + name + "\",\"role\":\"" + role + "\"}";
  }

  private static String body(SnowflakeId actorId, String... participants) {
    return "{\"actorEmployeeId\":\""
        + actorId.value()
        + "\",\"participants\":["
        + String.join(",", participants)
        + "]}";
  }

  /** Scrum Team 全員と、新規に入力したステークホルダー 1 人を登録する本文。 */
  private static String validBody(SnowflakeId actorId) {
    return body(
        actorId,
        participant(PO_ID, "山田 PO", "PRODUCT_OWNER"),
        participant(SM_ID, "佐藤 SM", "SCRUM_MASTER"),
        participant(DEVELOPER_ID, "鈴木 開発者", "DEVELOPER"),
        participant(null, "顧客 花子", "STAKEHOLDER"));
  }

  private MvcResult postParticipants(String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/" + sprintId.value() + "/sprint-review/participants")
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

  private @Nullable String attendeesInDb() {
    return jdbcTemplate.queryForObject(
        "SELECT attendees FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
        String.class,
        sprintId.value());
  }

  @Test
  @DisplayName("POが参加者登録APIを呼んだとき、200で参加者を返し、sprint_reviews.attendees にJSONで保存される（後置条件1）")
  void shouldPersistParticipantsInAttendees() throws Exception {
    startReview();

    MvcResult result = postParticipants(validBody(PO_ID));
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の列値を確かめる前に反映する
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(
            JsonPath.<List<String>>read(
                result.getResponse().getContentAsString(), "$.participants[*].name"))
        .containsExactly("山田 PO", "佐藤 SM", "鈴木 開発者", "顧客 花子");
    String attendees = attendeesInDb();
    assertThat(attendees).isNotNull();
    assertThat(JsonPath.<List<String>>read(attendees, "$[*].name"))
        .containsExactly("山田 PO", "佐藤 SM", "鈴木 開発者", "顧客 花子");
    assertThat(JsonPath.<List<String>>read(attendees, "$[*].role"))
        .containsExactly("PRODUCT_OWNER", "SCRUM_MASTER", "DEVELOPER", "STAKEHOLDER");
  }

  @Test
  @DisplayName("登録した後に参照APIを呼んだとき、DBから読み直した参加者が返る（ID・従業員IDは文字列）")
  void shouldReturnParticipantsFromQueryApi() throws Exception {
    startReview();
    postParticipants(validBody(SM_ID));
    entityManager.flush();
    // 1次キャッシュの値ではなく DB から読み直した値を確かめる
    entityManager.clear();

    MvcResult result = getReview();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$.participants[*].name"))
        .containsExactly("山田 PO", "佐藤 SM", "鈴木 開発者", "顧客 花子");
    assertThat(JsonPath.<String>read(json, "$.participants[2].employeeId"))
        .isEqualTo(String.valueOf(DEVELOPER_ID.value()));
    assertThat(JsonPath.<String>read(json, "$.participants[2].role")).isEqualTo("DEVELOPER");
    assertThat(JsonPath.<Object>read(json, "$.participants[3].employeeId")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.participants[0].id")).isInstanceOf(String.class);
  }

  @Test
  @DisplayName("登録したとき、参加者ごとにReviewParticipantRegistered（EVT-SR-003）が受信される（後置条件2）")
  void shouldPublishEventPerParticipant() throws Exception {
    startReview();

    postParticipants(validBody(PO_ID));

    assertThat(RECORDED_EVENTS)
        .extracting(ReviewParticipantRegistered::name)
        .containsExactly("山田 PO", "佐藤 SM", "鈴木 開発者", "顧客 花子");
    assertThat(RECORDED_EVENTS)
        .extracting(ReviewParticipantRegistered::role)
        .containsExactly(
            ReviewParticipantRole.PRODUCT_OWNER,
            ReviewParticipantRole.SCRUM_MASTER,
            ReviewParticipantRole.DEVELOPER,
            ReviewParticipantRole.STAKEHOLDER);
    assertThat(RECORDED_EVENTS)
        .allSatisfy(
            event -> {
              assertThat(event.sprintId()).isEqualTo(sprintId);
              assertThat(event.registeredBy()).isEqualTo(PO_ID);
            });
  }

  @Test
  @DisplayName("チームの開発者が登録したとき、403となり、attendees とイベントは変わらない（関連アクターは PO・SM）")
  void shouldRejectDeveloperActor() throws Exception {
    startReview();

    MvcResult result = postParticipants(validBody(DEVELOPER_ID));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(attendeesInDb()).isNull();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("開発者が参加者に含まれないとき、400となり、attendees とイベントは変わらない（制約1 Scrum Team は必須参加者）")
  void shouldRejectWhenTeamMemberMissing() throws Exception {
    startReview();

    MvcResult result =
        postParticipants(
            body(
                PO_ID,
                participant(PO_ID, "山田 PO", "PRODUCT_OWNER"),
                participant(SM_ID, "佐藤 SM", "SCRUM_MASTER")));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentAsString())
        .contains(String.valueOf(DEVELOPER_ID.value()));
    assertThat(attendeesInDb()).isNull();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("Scrum Team全員を登録した後に、ステークホルダーだけを追加で登録できる")
  void shouldAppendStakeholderAfterTeamRegistered() throws Exception {
    startReview();
    postParticipants(
        body(
            PO_ID,
            participant(PO_ID, "山田 PO", "PRODUCT_OWNER"),
            participant(SM_ID, "佐藤 SM", "SCRUM_MASTER"),
            participant(DEVELOPER_ID, "鈴木 開発者", "DEVELOPER")));

    MvcResult result = postParticipants(body(PO_ID, participant(null, "顧客 花子", "STAKEHOLDER")));
    entityManager.flush();

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<String>>read(attendeesInDb(), "$[*].name"))
        .containsExactly("山田 PO", "佐藤 SM", "鈴木 開発者", "顧客 花子");
    assertThat(RECORDED_EVENTS).hasSize(4);
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintに登録したとき、404となる（前置条件）")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    MvcResult result = postParticipants(validBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("読み込んだ後に別の更新でversionが進んでいたとき、登録の反映は楽観ロックで拒否される（同時登録）")
  void shouldRejectStaleVersion() {
    startReview();
    entityManager.flush();
    // 別のトランザクションが先に更新したことを、DB の version だけを進めて再現する
    jdbcTemplate.update(
        "UPDATE undecided_ag.sprint_reviews SET version = version + 1 WHERE sprint_id = ?",
        sprintId.value());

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
                    DEVELOPER_ID, "鈴木 開発者", ReviewParticipantRole.DEVELOPER))));

    // 楽観ロック違反の後はトランザクションが中断されるため、このテストの最後の操作にする
    assertThatThrownBy(() -> entityManager.flush())
        .isInstanceOfAny(OptimisticLockException.class, OptimisticLockingFailureException.class);
  }
}
