package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.query.SprintProgress;
import undecided.agiloom.sprintExecution.internal.query.SprintProgressQueryService;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("スプリント進捗確認の統合テスト（UC-SP-014）")
class ViewSprintProgressMediumTest {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private SprintProgressQueryService sprintProgressQueryService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private ImpedimentRepository impedimentRepository;
  @Autowired private DependencyRepository dependencyRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 970_000L;

  private SnowflakeId createSprint(@Nullable LocalDateTime deletedAt) {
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
            .createdAt(BASE)
            .updatedAt(BASE)
            .deletedAt(deletedAt)
            .build());
    return id;
  }

  private SnowflakeId createItem(
      SnowflakeId sprintId,
      TaskStatus status,
      LocalDateTime createdAt,
      @Nullable LocalDateTime deletedAt) {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            sprintId,
            SnowflakeId.of(raw + 500_000L),
            "作業 " + raw,
            status,
            null,
            createdAt,
            createdAt,
            deletedAt));
    return id;
  }

  private SnowflakeId createImpediment(
      SnowflakeId sprintId,
      ImpedimentStatus status,
      LocalDateTime createdAt,
      @Nullable LocalDateTime deletedAt) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    impedimentRepository.save(
        Impediment.create(
            id,
            sprintId,
            "障害",
            "阻害要因",
            null,
            null,
            status,
            status == ImpedimentStatus.RESOLVED ? createdAt.plusHours(1) : null,
            createdAt,
            createdAt,
            deletedAt));
    return id;
  }

  private SnowflakeId createDependency(
      SnowflakeId source,
      SnowflakeId target,
      LocalDateTime createdAt,
      @Nullable LocalDateTime deletedAt) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    dependencyRepository.save(
        Dependency.create(
            id, source, target, DependencyType.BLOCKS, null, createdAt, createdAt, deletedAt));
    return id;
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  @Test
  @DisplayName("作業状態は対象スプリントの未削除の項目を登録日時・IDの昇順で返し、件数と進捗率もそれだけで数える")
  void shouldReturnUndeletedItemsInOrderAndCountThem() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId otherSprintId = createSprint(null);
    SnowflakeId later = createItem(sprintId, TaskStatus.DONE, BASE.plusHours(2), null);
    SnowflakeId earlier = createItem(sprintId, TaskStatus.TODO, BASE.plusHours(1), null);
    SnowflakeId sameTime = createItem(sprintId, TaskStatus.IN_REVIEW, BASE.plusHours(2), null);
    createItem(sprintId, TaskStatus.DONE, BASE, BASE.plusHours(3));
    createItem(otherSprintId, TaskStatus.DONE, BASE, null);
    flushAndClear();

    SprintProgress result = sprintProgressQueryService.getProgress(sprintId);

    assertThat(result.sprint().getId()).isEqualTo(sprintId);
    assertThat(result.items())
        .extracting(SprintBacklogItem::getId)
        .containsExactly(earlier, later, sameTime);
    assertThat(result.statusCounts())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                TaskStatus.TODO, 1L,
                TaskStatus.IN_PROGRESS, 0L,
                TaskStatus.IN_REVIEW, 1L,
                TaskStatus.DONE, 1L));
    assertThat(result.totalItemCount()).isEqualTo(3L);
    assertThat(result.doneItemCount()).isEqualTo(1L);
    assertThat(result.progressRate()).isEqualTo(33);
  }

  @Test
  @DisplayName("リスクは対象スプリントの未削除・未解消の障害を登録順で返す")
  void shouldReturnUnresolvedImpedimentsAsRisks() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId otherSprintId = createSprint(null);
    SnowflakeId inProgress =
        createImpediment(sprintId, ImpedimentStatus.IN_PROGRESS, BASE.plusHours(2), null);
    SnowflakeId newOne = createImpediment(sprintId, ImpedimentStatus.NEW, BASE.plusHours(1), null);
    createImpediment(sprintId, ImpedimentStatus.RESOLVED, BASE, null);
    createImpediment(sprintId, ImpedimentStatus.NEW, BASE, BASE.plusHours(3));
    createImpediment(otherSprintId, ImpedimentStatus.NEW, BASE, null);
    flushAndClear();

    SprintProgress result = sprintProgressQueryService.getProgress(sprintId);

    assertThat(result.risks()).extracting(Impediment::getId).containsExactly(newOne, inProgress);
  }

  @Test
  @DisplayName("依存関係は依存元・依存先がともに対象スプリントの未削除項目で、未削除のものを登録日時・IDの昇順で返す")
  void shouldReturnDependenciesWithinSprintInOrder() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId otherSprintId = createSprint(null);
    SnowflakeId a = createItem(sprintId, TaskStatus.TODO, BASE, null);
    SnowflakeId b = createItem(sprintId, TaskStatus.TODO, BASE, null);
    SnowflakeId c = createItem(sprintId, TaskStatus.TODO, BASE, null);
    SnowflakeId deletedItem = createItem(sprintId, TaskStatus.TODO, BASE, BASE.plusHours(1));
    SnowflakeId otherItem = createItem(otherSprintId, TaskStatus.TODO, BASE, null);
    SnowflakeId otherItem2 = createItem(otherSprintId, TaskStatus.TODO, BASE, null);
    SnowflakeId later = createDependency(a, b, BASE.plusHours(2), null);
    SnowflakeId earlier = createDependency(b, c, BASE.plusHours(1), null);
    SnowflakeId sameTime = createDependency(c, a, BASE.plusHours(2), null);
    createDependency(a, c, BASE, BASE.plusHours(3));
    createDependency(a, otherItem, BASE, null);
    createDependency(a, deletedItem, BASE, null);
    createDependency(deletedItem, b, BASE, null);
    createDependency(otherItem, otherItem2, BASE, null);
    flushAndClear();

    SprintProgress result = sprintProgressQueryService.getProgress(sprintId);

    assertThat(result.dependencies())
        .extracting(Dependency::getId)
        .containsExactly(earlier, later, sameTime);
  }

  @Test
  @DisplayName("項目・障害・依存関係が無いスプリントは、進捗率0で各一覧が空になる")
  void shouldReturnEmptyProgressForEmptySprint() {
    SnowflakeId sprintId = createSprint(null);
    flushAndClear();

    SprintProgress result = sprintProgressQueryService.getProgress(sprintId);

    assertThat(result.items()).isEmpty();
    assertThat(result.risks()).isEmpty();
    assertThat(result.dependencies()).isEmpty();
    assertThat(result.totalItemCount()).isZero();
    assertThat(result.progressRate()).isZero();
  }

  @Test
  @DisplayName("存在しない・論理削除済みのスプリントはEntityNotFoundExceptionになる")
  void shouldThrowWhenSprintMissingOrDeleted() {
    SnowflakeId deletedSprintId = createSprint(BASE);
    flushAndClear();

    assertThatThrownBy(() -> sprintProgressQueryService.getProgress(SnowflakeId.of(999_997L)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThatThrownBy(() -> sprintProgressQueryService.getProgress(deletedSprintId))
        .isInstanceOf(EntityNotFoundException.class);
  }
}
