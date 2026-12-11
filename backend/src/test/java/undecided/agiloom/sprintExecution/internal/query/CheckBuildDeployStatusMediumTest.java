package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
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
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.PipelineStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ビルド・デプロイ状況の確認（UC-SP-019、#1076）の統合テスト。
 *
 * <p>ES-04 の接続先は到達できないアドレスに向け、実際の Bean 配線では接続失敗が CI/CD 連携例外になることを確かめる。
 * 正常系と存在確認は、スタブの CI/CD クライアントを渡したサービスで実 DB に対して確かめる。
 */
@Tag("medium")
@SpringBootTest(
    classes = ModulithDemoApplication.class,
    properties = "agiloom.ci-cd.base-url=http://127.0.0.1:1")
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("ビルド・デプロイ状況の確認の統合テスト（UC-SP-019）")
class CheckBuildDeployStatusMediumTest {

  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final BuildDeployStatus STUB_STATUS =
      new BuildDeployStatus(
          PipelineStatus.SUCCESS,
          "https://ci.example.com/builds/1076",
          PipelineStatus.RUNNING,
          "https://ci.example.com/deploys/1076");

  @Autowired private BuildDeployStatusQueryService buildDeployStatusQueryService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private ActivityRepository activityRepository;
  @Autowired private EntityManager entityManager;

  private final List<SnowflakeId> fetchedItemIds = new CopyOnWriteArrayList<>();
  private long nextId = 1_076_000L;

  @BeforeEach
  void setUp() {
    fetchedItemIds.clear();
  }

  private BuildDeployStatusQueryService serviceWithStubClient() {
    CiCdPipelineClient stubClient =
        new CiCdPipelineClient(RestClient.create(), null) {
          @Override
          BuildDeployStatus fetch(SnowflakeId sprintBacklogItemId) {
            fetchedItemIds.add(sprintBacklogItemId);
            return STUB_STATUS;
          }
        };
    return new BuildDeployStatusQueryService(
        sprintRepository, sprintBacklogItemRepository, stubClient);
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
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return id;
  }

  private SnowflakeId createItem(SnowflakeId sprintId, @Nullable LocalDateTime deletedAt) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            sprintId,
            SnowflakeId.of(7001L),
            "ログイン画面を実装する",
            TaskStatus.IN_PROGRESS,
            SnowflakeId.of(8001L),
            CREATED_AT,
            CREATED_AT,
            deletedAt));
    entityManager.flush();
    entityManager.clear();
    return id;
  }

  private SprintBacklogItem reload(SnowflakeId itemId) {
    entityManager.flush();
    entityManager.clear();
    return sprintBacklogItemRepository.findById(itemId).orElseThrow();
  }

  @Test
  @DisplayName("スプリント内の項目を指定したとき、ES-04 の状況を返し、項目とアクティビティを変更しない")
  void shouldReturnStatusWithoutChangingState() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, null);
    SprintBacklogItem before = reload(itemId);
    long activitiesBefore = activityRepository.count();

    BuildDeployStatus result =
        serviceWithStubClient().getBuildDeployStatus(sprintId, itemId);

    assertThat(result).isEqualTo(STUB_STATUS);
    assertThat(fetchedItemIds).containsExactly(itemId);
    SprintBacklogItem after = reload(itemId);
    assertThat(after.getVersion()).isEqualTo(before.getVersion());
    assertThat(after.getUpdatedAt()).isEqualTo(before.getUpdatedAt());
    assertThat(after.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(activityRepository.count()).isEqualTo(activitiesBefore);
  }

  @Test
  @DisplayName("別スプリントの項目を指定したとき、404相当の例外になり ES-04 を呼ばない")
  void shouldRejectItemOfAnotherSprint() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId otherSprintId = createSprint();
    SnowflakeId otherItemId = createItem(otherSprintId, null);

    assertThatThrownBy(
            () -> serviceWithStubClient().getBuildDeployStatus(sprintId, otherItemId))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(fetchedItemIds).isEmpty();
  }

  @Test
  @DisplayName("論理削除済みの項目を指定したとき、404相当の例外になり ES-04 を呼ばない")
  void shouldRejectDeletedItem() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId deletedItemId = createItem(sprintId, CREATED_AT.plusDays(1));

    assertThatThrownBy(
            () -> serviceWithStubClient().getBuildDeployStatus(sprintId, deletedItemId))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(fetchedItemIds).isEmpty();
  }

  @Test
  @DisplayName("ES-04 に接続できないとき、配線済みのサービスは CI/CD 連携例外を投げ、項目を変更しない（代替フロー4a）")
  void shouldThrowCiCdExceptionWhenEs04Unreachable() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId itemId = createItem(sprintId, null);
    SprintBacklogItem before = reload(itemId);
    long activitiesBefore = activityRepository.count();

    assertThatThrownBy(() -> buildDeployStatusQueryService.getBuildDeployStatus(sprintId, itemId))
        .isInstanceOf(CiCdPipelineException.class);

    SprintBacklogItem after = reload(itemId);
    assertThat(after.getVersion()).isEqualTo(before.getVersion());
    assertThat(after.getUpdatedAt()).isEqualTo(before.getUpdatedAt());
    assertThat(activityRepository.count()).isEqualTo(activitiesBefore);
  }
}
