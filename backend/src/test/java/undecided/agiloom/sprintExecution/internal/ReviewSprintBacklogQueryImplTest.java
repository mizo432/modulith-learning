package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReviewSprintBacklogQueryImplの単体テスト（UC-SR-002 完了・未完了の照会）")
class ReviewSprintBacklogQueryImplTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(3001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);

  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;

  private ReviewSprintBacklogQueryImpl query;

  @BeforeEach
  void setUp() {
    query = new ReviewSprintBacklogQueryImpl(sprintBacklogItemRepository);
  }

  private static SprintBacklogItem item(SnowflakeId id, TaskStatus status) {
    return SprintBacklogItem.create(
        id, SPRINT_ID, SnowflakeId.of(5001L), "作業", status, null, NOW, NOW, null);
  }

  private void givenItems(SprintBacklogItem... items) {
    when(sprintBacklogItemRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(
            SPRINT_ID))
        .thenReturn(List.of(items));
  }

  @Test
  @DisplayName("完了（DONE）の項目は、Sprint Backlog項目IDを持ち完了として返す")
  void shouldReturnDoneForDoneItem() {
    givenItems(item(ITEM_ID, TaskStatus.DONE));

    List<ReviewSprintBacklogItem> result = query.findBySprintId(SPRINT_ID);

    assertThat(result)
        .singleElement()
        .satisfies(
            found -> {
              assertThat(found.sprintBacklogItemId()).isEqualTo(ITEM_ID);
              assertThat(found.done()).isTrue();
            });
  }

  @ParameterizedTest(name = "{0} の項目は完了でない")
  @EnumSource(
      value = TaskStatus.class,
      names = {"TODO", "IN_PROGRESS", "IN_REVIEW"})
  @DisplayName("未着手・作業中・レビュー中の項目は未完了として返す（レビュー中は完了扱いにしない）")
  void shouldReturnNotDoneForOtherStatuses(TaskStatus status) {
    givenItems(item(ITEM_ID, status));

    assertThat(query.findBySprintId(SPRINT_ID))
        .singleElement()
        .satisfies(found -> assertThat(found.done()).isFalse());
  }

  @Test
  @DisplayName("複数の項目は、すべて取りこぼさずに返す")
  void shouldReturnAllItems() {
    SnowflakeId otherId = SnowflakeId.of(3002L);
    givenItems(item(ITEM_ID, TaskStatus.DONE), item(otherId, TaskStatus.TODO));

    assertThat(query.findBySprintId(SPRINT_ID))
        .extracting(ReviewSprintBacklogItem::sprintBacklogItemId)
        .containsExactly(ITEM_ID, otherId);
  }

  @Test
  @DisplayName("項目がないSprintでは空を返す")
  void shouldReturnEmptyWhenNoItems() {
    givenItems();

    assertThat(query.findBySprintId(SPRINT_ID)).isEmpty();
  }
}
