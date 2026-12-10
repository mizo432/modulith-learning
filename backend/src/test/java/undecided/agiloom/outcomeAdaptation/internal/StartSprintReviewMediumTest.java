package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.hibernate.exception.ConstraintViolationException;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStarted;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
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
 * Sprint Review開始（UC-SR-001）の統合テスト。
 *
 * <p>実際の ScrumTeam（PO/SM）と Sprint を保存し、検証ポートの実装（sprintExecution・productDiscovery 側）を
 * 経由して開始できること、制約違反で保存・イベント発行が起きないことを確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, StartSprintReviewMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Sprint Review開始の統合テスト（UC-SR-001）")
class StartSprintReviewMediumTest {

  static final List<SprintReviewStarted> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    SprintReviewStartedRecorder sprintReviewStartedRecorder() {
      return new SprintReviewStartedRecorder();
    }
  }

  static class SprintReviewStartedRecorder {
    @EventListener
    void on(SprintReviewStarted event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(930_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(930_002L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(930_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintReviewQueryService sprintReviewQueryService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;
  @Autowired private Clock clock;

  private long nextId = 920_000L;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SR統合テスト用プロダクト")
                .description("UC-SR-001")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("PO")
            .smEmployeeId(SM_ID)
            .smName("SM")
            .memberEmployeeIds(List.of(PO_ID, SM_ID, MEMBER_ID))
            .product(product)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return teamId;
  }

  private SnowflakeId createSprint(SprintStatus status) {
    SnowflakeId sprintId = SnowflakeId.of(nextId++);
    sprintRepository.save(
        Sprint.builder()
            .id(sprintId)
            .productId(SnowflakeId.of(nextId++))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(status)
            .teamId(createTeam())
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return sprintId;
  }

  @Test
  @DisplayName("POが終了済みSprintで開始したとき、準備中・version 0・当日の開催日で保存され、参照できる")
  void shouldPersistPreparingSprintReview() {
    SnowflakeId sprintId = createSprint(SprintStatus.COMPLETED);
    LocalDate today = LocalDate.now(clock);

    SnowflakeId id =
        startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の列値を確かめる前に反映する
    entityManager.flush();

    SprintReview found = sprintReviewQueryService.findBySprintId(sprintId).orElseThrow();
    assertThat(found.getId()).isEqualTo(id);
    assertThat(found.getStatus()).isEqualTo(SprintReviewStatus.PREPARING);
    assertThat(found.getReviewDate()).isEqualTo(today);
    assertThat(found.getVersion()).isEqualTo(0L);
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT status FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
                String.class,
                sprintId.value()))
        .isEqualTo("PREPARING");
  }

  @Test
  @DisplayName("開始したとき、SprintReviewStarted（EVT-SR-001）が1回発行される")
  void shouldPublishSprintReviewStarted() {
    SnowflakeId sprintId = createSprint(SprintStatus.COMPLETED);

    SnowflakeId id =
        startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    SprintReviewStarted event = RECORDED_EVENTS.get(0);
    assertThat(event.sprintReviewId()).isEqualTo(id);
    assertThat(event.sprintId()).isEqualTo(sprintId);
    assertThat(event.startedBy()).isEqualTo(PO_ID);
    assertThat(event.startedAt()).isNotNull();
  }

  @Test
  @DisplayName("SMも開始できる")
  void shouldAllowScrumMaster() {
    SnowflakeId sprintId = createSprint(SprintStatus.COMPLETED);

    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, SM_ID));

    assertThat(sprintReviewQueryService.findBySprintId(sprintId)).isPresent();
  }

  @Test
  @DisplayName("PO/SMでないチームメンバーが開始したとき、権限エラーとなり保存もイベント発行もされない")
  void shouldRejectTeamMember() {
    SnowflakeId sprintId = createSprint(SprintStatus.COMPLETED);

    assertThatThrownBy(
            () ->
                startSprintReviewCommandService.execute(
                    new StartSprintReviewCommand(sprintId, MEMBER_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertThat(sprintReviewQueryService.findBySprintId(sprintId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("進行中のSprintで開始したとき、IllegalStateExceptionとなり保存されない")
  void shouldRejectActiveSprint() {
    SnowflakeId sprintId = createSprint(SprintStatus.ACTIVE);

    assertThatThrownBy(
            () ->
                startSprintReviewCommandService.execute(
                    new StartSprintReviewCommand(sprintId, PO_ID)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(sprintReviewQueryService.findBySprintId(sprintId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("存在しないSprintで開始したとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundForMissingSprint() {
    assertThatThrownBy(
            () ->
                startSprintReviewCommandService.execute(
                    new StartSprintReviewCommand(SnowflakeId.of(999_999_999L), PO_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("同じSprintで2回開始したとき、2回目はIllegalStateExceptionとなり、Reviewは1件のまま")
  void shouldRejectSecondStartForSameSprint() {
    SnowflakeId sprintId = createSprint(SprintStatus.COMPLETED);
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));

    assertThatThrownBy(
            () ->
                startSprintReviewCommandService.execute(
                    new StartSprintReviewCommand(sprintId, SM_ID)))
        .isInstanceOf(IllegalStateException.class);
    entityManager.flush();
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM undecided_ag.sprint_reviews WHERE sprint_id = ?",
                Long.class,
                sprintId.value()))
        .isEqualTo(1L);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("アプリの事前確認を経ずに同じSprintへ2行目を書き込むと、DBの一意制約で拒否される（同時開始の最後の防御）")
  void shouldRejectDuplicateRowByUniqueConstraint() {
    SnowflakeId sprintId = createSprint(SprintStatus.COMPLETED);
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
    entityManager.flush();

    // サービスの事前確認を通さずに 2 行目を直接永続化する。
    // test プロファイルの id 列は Hibernate の生成型になるため、JDBC で値を直書きせず JPA 経由で書き込む。
    // 一意制約違反の後はトランザクションが中断されるため、このテストの最後の操作にする
    entityManager.persist(
        SprintReview.start(
            SnowflakeId.of(nextId++), sprintId, LocalDate.now(clock), LocalDateTime.now(clock)));
    assertThatThrownBy(() -> entityManager.flush())
        .isInstanceOfSatisfying(
            ConstraintViolationException.class,
            violation ->
                assertThat(violation.getConstraintName())
                    .containsIgnoringCase("uk_sprint_reviews_sprint"));
  }
}
