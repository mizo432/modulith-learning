package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.hibernate.exception.ConstraintViolationException;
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
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidateQuery;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.internal.command.LinkSprintSourceControlInfoCommand;
import undecided.agiloom.sprintExecution.internal.command.LinkSprintSourceControlInfoCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintSourceControlLinkQueryService;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLinked;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ソース管理情報関連付けの統合テスト（UC-SP-018）。
 *
 * <p>ES-03（GitHub）は呼ばず、{@link SourceControlCandidateQuery} をスタブに差し替える。
 * ポート実装と GitHub クライアントの結合は requirementBacklog 側の small テストで検証する。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  LinkSprintSourceControlInfoMediumTest.StubConfiguration.class
})
@Transactional
@DisplayName("ソース管理情報関連付けの統合テスト（UC-SP-018）")
class LinkSprintSourceControlInfoMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();
  static final StubSourceControlCandidateQuery STUB = new StubSourceControlCandidateQuery();

  @TestConfiguration
  static class StubConfiguration {
    @Bean
    @Primary
    SourceControlCandidateQuery stubSourceControlCandidateQuery() {
      return STUB;
    }

    @Bean
    SourceControlLinkEventRecorder sourceControlLinkEventRecorder() {
      return new SourceControlLinkEventRecorder();
    }
  }

  static class SourceControlLinkEventRecorder {
    @EventListener
    void on(SprintBacklogItemSourceControlLinked event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ActivityRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  /** ES-03 の代わりに、テストごとに設定した候補を返すか、設定した例外を投げる。 */
  static class StubSourceControlCandidateQuery implements SourceControlCandidateQuery {
    private volatile List<SourceControlCandidate> candidates = List.of();
    private volatile @Nullable RuntimeException failure;
    final List<SnowflakeId> requestedBacklogItemIds = new CopyOnWriteArrayList<>();

    void reset() {
      candidates = List.of();
      failure = null;
      requestedBacklogItemIds.clear();
    }

    @Override
    public List<SourceControlCandidate> fetchCandidates(
        SnowflakeId backlogItemId, SourceControlLinkType linkType) {
      requestedBacklogItemIds.add(backlogItemId);
      RuntimeException toThrow = failure;
      if (toThrow != null) {
        throw toThrow;
      }
      return candidates.stream().filter(c -> c.linkType() == linkType).toList();
    }
  }

  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final String SHA = "0123456789abcdef0123456789abcdef01234567";
  private static final String COMMIT_TITLE = "feat: ソース管理情報を関連付ける";
  private static final String COMMIT_URL =
      "https://github.com/mizo432/modulith-learning/commit/" + SHA;

  @Autowired private LinkSprintSourceControlInfoCommandService commandService;
  @Autowired private SprintSourceControlLinkQueryService linkQueryService;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ActivityRepository activityRepository;
  @Autowired private SprintBacklogItemSourceControlLinkRepository linkRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private long nextId = 1_075_000L;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    STUB.reset();
    STUB.candidates =
        List.of(
            new SourceControlCandidate(SourceControlLinkType.COMMIT, SHA, COMMIT_TITLE, COMMIT_URL),
            new SourceControlCandidate(SourceControlLinkType.BRANCH, SHA, SHA, null));
  }

  private SnowflakeId createSprint() {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(raw + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.ACTIVE)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(NOW)
            .updatedAt(NOW)
            .build());
    return id;
  }

  private SprintBacklogItem createItem(SnowflakeId sprintId) {
    long raw = nextId++;
    return sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            SnowflakeId.of(raw),
            sprintId,
            SnowflakeId.of(raw + 500_000L),
            "作業 " + raw,
            TaskStatus.IN_PROGRESS,
            null,
            NOW,
            NOW,
            null));
  }

  private LinkSprintSourceControlInfoCommand link(
      SnowflakeId sprintId, SnowflakeId itemId, SourceControlLinkType linkType) {
    return LinkSprintSourceControlInfoCommand.builder()
        .sprintId(sprintId)
        .sprintBacklogItemId(itemId)
        .linkType(linkType)
        .identifier(SHA)
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  private int linkCount(SnowflakeId itemId) {
    Integer count =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.sprint_backlog_item_source_control_links"
                + " WHERE sprint_backlog_item_id = ?",
            Integer.class,
            itemId.value());
    return count == null ? 0 : count;
  }

  @Test
  @DisplayName("関連付けたとき、ES-03の情報がversion 0でDBに保存され、アクティビティが記録される")
  void shouldPersistLink() {
    SnowflakeId sprintId = createSprint();
    SprintBacklogItem item = createItem(sprintId);

    SnowflakeId id =
        commandService.execute(link(sprintId, item.getId(), SourceControlLinkType.COMMIT));
    entityManager.flush();
    entityManager.clear();

    SprintBacklogItemSourceControlLink found = linkQueryService.findById(id).orElseThrow();
    assertThat(found.getSprintBacklogItemId()).isEqualTo(item.getId());
    assertThat(found.getLinkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(found.getIdentifier()).isEqualTo(SHA);
    assertThat(found.getTitle()).isEqualTo(COMMIT_TITLE);
    assertThat(found.getUrl()).isEqualTo(COMMIT_URL);
    assertThat(found.getLinkedBy()).isEqualTo(ACTOR_ID);
    assertThat(found.getVersion()).isZero();
    assertThat(STUB.requestedBacklogItemIds).containsExactly(item.getBacklogItemId());
    List<Activity> activities = activityRepository.findBySprintId(sprintId);
    assertThat(activities).hasSize(1);
    assertThat(activities.get(0).getActivityType()).isEqualTo(ActivityType.SOURCE_CONTROL_LINKED);
    assertThat(activities.get(0).getTargetItemId()).isEqualTo(item.getId());
  }

  @Test
  @DisplayName("関連付けたとき、EVT-SP-014とEVT-SP-016がこの順にリスナーへ届く")
  void shouldPublishEvents() {
    SnowflakeId sprintId = createSprint();
    SprintBacklogItem item = createItem(sprintId);

    SnowflakeId id =
        commandService.execute(link(sprintId, item.getId(), SourceControlLinkType.COMMIT));

    assertThat(RECORDED_EVENTS).hasSize(2);
    assertThat(RECORDED_EVENTS.get(0)).isInstanceOf(SprintBacklogItemSourceControlLinked.class);
    SprintBacklogItemSourceControlLinked linked =
        (SprintBacklogItemSourceControlLinked) RECORDED_EVENTS.get(0);
    assertThat(linked.linkId()).isEqualTo(id);
    assertThat(linked.sprintId()).isEqualTo(sprintId);
    assertThat(linked.sprintBacklogItemId()).isEqualTo(item.getId());
    assertThat(RECORDED_EVENTS.get(1)).isInstanceOf(ActivityRecorded.class);
  }

  @Test
  @DisplayName("同じ項目・種別・識別子を重ねて関連付けるとき、IllegalStateExceptionとなり1件のまま")
  void shouldRejectDuplicate() {
    SnowflakeId sprintId = createSprint();
    SprintBacklogItem item = createItem(sprintId);
    commandService.execute(link(sprintId, item.getId(), SourceControlLinkType.COMMIT));
    entityManager.flush();

    assertThatThrownBy(
            () ->
                commandService.execute(
                    link(sprintId, item.getId(), SourceControlLinkType.COMMIT)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(linkCount(item.getId())).isEqualTo(1);
  }

  @Test
  @DisplayName("同じ識別子でも種別が異なれば、別の関連付けとして保存できる")
  void shouldAllowSameIdentifierWithOtherType() {
    SnowflakeId sprintId = createSprint();
    SprintBacklogItem item = createItem(sprintId);
    commandService.execute(link(sprintId, item.getId(), SourceControlLinkType.COMMIT));
    entityManager.flush();

    commandService.execute(link(sprintId, item.getId(), SourceControlLinkType.BRANCH));
    entityManager.flush();

    assertThat(linkCount(item.getId())).isEqualTo(2);
  }

  @Test
  @DisplayName("同じ項目・種別・識別子の行を重複チェックを通さずに保存しようとしたとき、DBの一意制約で拒否される")
  void shouldEnforceUniqueConstraint() {
    SnowflakeId sprintId = createSprint();
    SprintBacklogItem item = createItem(sprintId);
    commandService.execute(link(sprintId, item.getId(), SourceControlLinkType.COMMIT));
    entityManager.flush();
    SprintBacklogItemSourceControlLink duplicate =
        SprintBacklogItemSourceControlLink.create(
            SnowflakeId.of(nextId++),
            item.getId(),
            SourceControlLinkType.COMMIT,
            SHA,
            null,
            null,
            ACTOR_ID,
            NOW,
            NOW);

    assertThatThrownBy(
            () -> {
              linkRepository.save(duplicate);
              entityManager.flush();
            })
        .isInstanceOfSatisfying(
            ConstraintViolationException.class,
            ex ->
                assertThat(ex.getConstraintName())
                    .isEqualTo("uq_sprint_backlog_item_source_control_links"));
  }

  @Test
  @DisplayName("ES-03への接続に失敗したとき、関連付け・アクティビティ・イベントは作られない（代替フロー4a）")
  void shouldNotPersistWhenEs03Fails() {
    SnowflakeId sprintId = createSprint();
    SprintBacklogItem item = createItem(sprintId);
    STUB.failure = new SourceControlExternalException("GitHub API connection failed");

    assertThatThrownBy(
            () ->
                commandService.execute(
                    link(sprintId, item.getId(), SourceControlLinkType.COMMIT)))
        .isInstanceOf(SourceControlExternalException.class);
    entityManager.flush();

    assertThat(linkCount(item.getId())).isZero();
    assertThat(activityRepository.findBySprintId(sprintId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
