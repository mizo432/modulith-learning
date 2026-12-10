package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintBacklogItemQueryServiceのテスト（UC-SR-001 基本フロー3・4）")
class SprintBacklogItemQueryServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 10, 0);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;

  private SprintBacklogItemQueryService service;

  @BeforeEach
  void setUp() {
    service = new SprintBacklogItemQueryService(sprintRepository, sprintBacklogItemRepository);
  }

  private static Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3001L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.COMPLETED)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(NOW)
        .updatedAt(NOW)
        .deletedAt(deletedAt)
        .build();
  }

  private static SprintBacklogItem item(
      long id, TaskStatus status, @Nullable LocalDateTime deletedAt) {
    return SprintBacklogItem.create(
        SnowflakeId.of(id),
        SPRINT_ID,
        SnowflakeId.of(id + 100L),
        "作業" + id,
        status,
        null,
        NOW,
        NOW,
        deletedAt);
  }

  @Test
  @DisplayName("Sprintの項目一覧を取得したとき、論理削除済みを除き、完了・未完了の項目を返す")
  void shouldReturnUndeletedItemsOfSprint() {
    SprintBacklogItem done = item(6001L, TaskStatus.DONE, null);
    SprintBacklogItem todo = item(6002L, TaskStatus.TODO, null);
    SprintBacklogItem deleted = item(6003L, TaskStatus.IN_PROGRESS, NOW);
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findBySprintId(SPRINT_ID))
        .thenReturn(List.of(done, deleted, todo));

    List<SprintBacklogItem> result = service.findAllBySprintId(SPRINT_ID);

    assertThat(result).containsExactly(done, todo);
  }

  @Test
  @DisplayName("Sprintが存在しないとき、EntityNotFoundExceptionとなり項目を参照しない")
  void shouldThrowWhenSprintNotFound() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.findAllBySprintId(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(sprintBacklogItemRepository);
  }

  @Test
  @DisplayName("Sprintが論理削除済みのとき、EntityNotFoundExceptionとなり項目を参照しない")
  void shouldThrowWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(NOW)));

    assertThatThrownBy(() -> service.findAllBySprintId(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(sprintBacklogItemRepository);
  }
}
