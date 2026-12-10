package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.sprintExecution.internal.DependencyRepository;
import undecided.agiloom.sprintExecution.internal.ImpedimentRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintProgressQueryServiceのテスト（UC-SP-014 スプリント進捗を確認する）")
class SprintProgressQueryServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ITEM_A = SnowflakeId.of(6001L);
  private static final SnowflakeId ITEM_B = SnowflakeId.of(6002L);
  private static final SnowflakeId ITEM_C = SnowflakeId.of(6003L);
  private static final SnowflakeId OUTSIDE_ITEM = SnowflakeId.of(6999L);
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(4001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 10, 0);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private ImpedimentRepository impedimentRepository;
  @Mock private DependencyRepository dependencyRepository;

  private SprintProgressQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new SprintProgressQueryService(
            sprintRepository, sprintBacklogItemRepository, impedimentRepository, dependencyRepository);
  }

  private static Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3001L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(NOW)
        .updatedAt(NOW)
        .deletedAt(deletedAt)
        .build();
  }

  private static SprintBacklogItem item(SnowflakeId id, TaskStatus status) {
    return SprintBacklogItem.create(
        id, SPRINT_ID, BACKLOG_ITEM_ID, "作業", status, null, NOW, NOW, null);
  }

  private static Impediment impediment(long id, ImpedimentStatus status) {
    return Impediment.create(
        SnowflakeId.of(id),
        SPRINT_ID,
        "障害 " + id,
        "阻害要因",
        null,
        null,
        status,
        status == ImpedimentStatus.RESOLVED ? NOW : null,
        NOW,
        NOW,
        null);
  }

  private static Dependency dependency(long id, SnowflakeId source, SnowflakeId target) {
    return Dependency.create(
        SnowflakeId.of(id), source, target, DependencyType.BLOCKS, null, NOW, NOW, null);
  }

  private void givenSprintWithItems(List<SprintBacklogItem> items) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(
            SPRINT_ID))
        .thenReturn(items);
    when(impedimentRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(SPRINT_ID))
        .thenReturn(List.of());
  }

  private void givenDependenciesOf(Set<SnowflakeId> sourceIds, List<Dependency> dependencies) {
    when(dependencyRepository.findBySourceItemIdInAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(
            argThat(ids -> ids != null && Set.copyOf(ids).equals(sourceIds))))
        .thenReturn(dependencies);
  }

  @Test
  @DisplayName("進捗を取得したとき、対象スプリントと未削除の項目を取得順のまま返す")
  void shouldReturnSprintAndItemsInRepositoryOrder() {
    SprintBacklogItem b = item(ITEM_B, TaskStatus.TODO);
    SprintBacklogItem a = item(ITEM_A, TaskStatus.IN_PROGRESS);
    givenSprintWithItems(List.of(b, a));
    givenDependenciesOf(Set.of(ITEM_A, ITEM_B), List.of());

    SprintProgress result = service.getProgress(SPRINT_ID);

    assertThat(result.sprint().getId()).isEqualTo(SPRINT_ID);
    assertThat(result.items()).containsExactly(b, a);
  }

  @Test
  @DisplayName("3件中2件が完了のとき、状態ごとの件数は4状態すべてを持ち、進捗率は切り捨てて66になる")
  void shouldCountByStatusAndTruncateProgressRate() {
    givenSprintWithItems(
        List.of(
            item(ITEM_A, TaskStatus.TODO),
            item(ITEM_B, TaskStatus.DONE),
            item(ITEM_C, TaskStatus.DONE)));
    givenDependenciesOf(Set.of(ITEM_A, ITEM_B, ITEM_C), List.of());

    SprintProgress result = service.getProgress(SPRINT_ID);

    assertThat(result.statusCounts())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                TaskStatus.TODO, 1L,
                TaskStatus.IN_PROGRESS, 0L,
                TaskStatus.IN_REVIEW, 0L,
                TaskStatus.DONE, 2L));
    assertThat(result.totalItemCount()).isEqualTo(3L);
    assertThat(result.doneItemCount()).isEqualTo(2L);
    assertThat(result.progressRate()).isEqualTo(66);
  }

  @Test
  @DisplayName("レビュー中の項目は完了として数えない")
  void shouldNotCountInReviewAsDone() {
    givenSprintWithItems(
        List.of(item(ITEM_A, TaskStatus.IN_REVIEW), item(ITEM_B, TaskStatus.DONE)));
    givenDependenciesOf(Set.of(ITEM_A, ITEM_B), List.of());

    SprintProgress result = service.getProgress(SPRINT_ID);

    assertThat(result.statusCounts()).containsEntry(TaskStatus.IN_REVIEW, 1L);
    assertThat(result.doneItemCount()).isEqualTo(1L);
    assertThat(result.progressRate()).isEqualTo(50);
  }

  @Test
  @DisplayName("すべての項目が完了のとき、進捗率は100になる")
  void shouldReturn100WhenAllItemsDone() {
    givenSprintWithItems(List.of(item(ITEM_A, TaskStatus.DONE), item(ITEM_B, TaskStatus.DONE)));
    givenDependenciesOf(Set.of(ITEM_A, ITEM_B), List.of());

    SprintProgress result = service.getProgress(SPRINT_ID);

    assertThat(result.progressRate()).isEqualTo(100);
    assertThat(result.doneItemCount()).isEqualTo(2L);
  }

  @Test
  @DisplayName("項目が0件のとき、進捗率は0・件数はすべて0で、依存関係は検索せず空を返す")
  void shouldReturnZeroProgressWithoutDependencySearchWhenNoItems() {
    givenSprintWithItems(List.of());

    SprintProgress result = service.getProgress(SPRINT_ID);

    assertThat(result.items()).isEmpty();
    assertThat(result.totalItemCount()).isZero();
    assertThat(result.doneItemCount()).isZero();
    assertThat(result.progressRate()).isZero();
    assertThat(result.statusCounts())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                TaskStatus.TODO, 0L,
                TaskStatus.IN_PROGRESS, 0L,
                TaskStatus.IN_REVIEW, 0L,
                TaskStatus.DONE, 0L));
    assertThat(result.dependencies()).isEmpty();
    verifyNoInteractions(dependencyRepository);
  }

  @Test
  @DisplayName("リスクは未解消（新規・対応中）の障害だけを取得順に返し、解消済みを含めない")
  void shouldReturnOnlyUnresolvedImpedimentsAsRisks() {
    Impediment newOne = impediment(5001L, ImpedimentStatus.NEW);
    Impediment resolved = impediment(5002L, ImpedimentStatus.RESOLVED);
    Impediment inProgress = impediment(5003L, ImpedimentStatus.IN_PROGRESS);
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(
            SPRINT_ID))
        .thenReturn(List.of());
    when(impedimentRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(SPRINT_ID))
        .thenReturn(List.of(newOne, resolved, inProgress));

    SprintProgress result = service.getProgress(SPRINT_ID);

    assertThat(result.risks()).containsExactly(newOne, inProgress);
    assertThat(result.risks())
        .extracting(Impediment::getStatus)
        .doesNotContain(ImpedimentStatus.RESOLVED);
  }

  @Test
  @DisplayName("依存関係は依存元・依存先がともにスプリントの未削除項目であるものだけを取得順に返す")
  void shouldReturnOnlyDependenciesWithinSprintItems() {
    Dependency inside = dependency(7001L, ITEM_A, ITEM_B);
    Dependency toOutside = dependency(7002L, ITEM_A, OUTSIDE_ITEM);
    Dependency insideLater = dependency(7003L, ITEM_B, ITEM_A);
    givenSprintWithItems(List.of(item(ITEM_A, TaskStatus.TODO), item(ITEM_B, TaskStatus.TODO)));
    givenDependenciesOf(Set.of(ITEM_A, ITEM_B), List.of(inside, toOutside, insideLater));

    SprintProgress result = service.getProgress(SPRINT_ID);

    assertThat(result.dependencies()).containsExactly(inside, insideLater);
    assertThat(result.dependencies())
        .extracting(Dependency::getTargetItemId)
        .doesNotContain(OUTSIDE_ITEM);
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionを投げ、他のデータを検索しない")
  void shouldThrowWhenSprintNotFound() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getProgress(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");
    verifyNoInteractions(sprintBacklogItemRepository, impedimentRepository, dependencyRepository);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionを投げ、他のデータを検索しない")
  void shouldThrowWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(NOW)));

    assertThatThrownBy(() -> service.getProgress(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(sprintBacklogItemRepository, impedimentRepository, dependencyRepository);
  }
}
