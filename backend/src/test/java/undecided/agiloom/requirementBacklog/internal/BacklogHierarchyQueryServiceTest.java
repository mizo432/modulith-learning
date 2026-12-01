package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.BacklogHierarchy;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("BacklogHierarchyQueryServiceの単体テスト（UC-BL-011）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BacklogHierarchyQueryServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);

  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private BacklogHierarchyRepository hierarchyRepository;

  /** childItemId をキーにしたインメモリの階層ストア。 */
  private final Map<SnowflakeId, BacklogHierarchy> store = new HashMap<>();

  private BacklogHierarchyQueryService service;

  @BeforeEach
  void setUp() {
    service = new BacklogHierarchyQueryService(backlogItemRepository, hierarchyRepository);
    when(hierarchyRepository.findByChildItemId(any()))
        .thenAnswer(invocation -> Optional.ofNullable(store.get(invocation.getArgument(0))));
    when(hierarchyRepository.findByParentItemId(any()))
        .thenAnswer(
            invocation -> {
              SnowflakeId parentId = invocation.getArgument(0);
              return store.values().stream()
                  .filter(h -> h.getParentItemId().equals(parentId))
                  .toList();
            });
  }

  private void givenItem(long id) {
    BacklogItem item =
        BacklogItem.builder()
            .id(SnowflakeId.of(id))
            .title("項目" + id)
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(backlogItemRepository.findById(SnowflakeId.of(id))).thenReturn(Optional.of(item));
  }

  private void givenRelation(long parentId, long childId, int level) {
    store.put(
        SnowflakeId.of(childId),
        BacklogHierarchy.builder()
            .id(SnowflakeId.of(5000L + childId))
            .parentItemId(SnowflakeId.of(parentId))
            .childItemId(SnowflakeId.of(childId))
            .level(level)
            .createdAt(LocalDateTime.now())
            .build());
  }

  @Test
  @DisplayName("階層が設定された項目を参照したとき、親と子一覧（タイトル・level）が返ること")
  void shouldReturnParentAndChildren() {
    givenItem(1L);
    givenItem(3L);
    givenItem(4L);
    givenRelation(1L, 2L, 2);
    givenRelation(2L, 3L, 3);
    givenRelation(2L, 4L, 3);

    BacklogHierarchyResponse response = service.getHierarchy(SnowflakeId.of(2L));

    assertThat(response.getBacklogItemId()).isEqualTo(SnowflakeId.of(2L));
    assertThat(response.getParent()).isNotNull();
    assertThat(response.getParent().getItemId()).isEqualTo(SnowflakeId.of(1L));
    assertThat(response.getParent().getTitle()).isEqualTo("項目1");
    assertThat(response.getParent().getLevel()).isEqualTo(1);
    assertThat(response.getChildren())
        .extracting(BacklogHierarchyEntry::getItemId)
        .containsExactlyInAnyOrder(SnowflakeId.of(3L), SnowflakeId.of(4L));
    assertThat(response.getChildren())
        .allSatisfy(entry -> assertThat(entry.getLevel()).isEqualTo(3));
  }

  @Test
  @DisplayName("階層が未設定の項目を参照したとき、親なし・子なしが返ること")
  void shouldReturnEmptyWhenNoHierarchy() {
    BacklogHierarchyResponse response = service.getHierarchy(SnowflakeId.of(9L));

    assertThat(response.getBacklogItemId()).isEqualTo(SnowflakeId.of(9L));
    assertThat(response.getParent()).isNull();
    assertThat(response.getChildren()).isEmpty();
  }
}
