package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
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
@DisplayName("RemoveBacklogHierarchyCommandServiceの単体テスト（UC-BL-011）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RemoveBacklogHierarchyCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);

  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private BacklogHierarchyRepository hierarchyRepository;

  /** childItemId をキーにしたインメモリの階層ストア。 */
  private final Map<SnowflakeId, BacklogHierarchy> store = new HashMap<>();

  private RemoveBacklogHierarchyCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new RemoveBacklogHierarchyCommandService(
            backlogItemRepository, scrumTeamSubsetRepository, hierarchyRepository);
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    when(hierarchyRepository.save(any(BacklogHierarchy.class)))
        .thenAnswer(
            invocation -> {
              BacklogHierarchy hierarchy = invocation.getArgument(0);
              store.put(hierarchy.getChildItemId(), hierarchy);
              return hierarchy;
            });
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
    when(hierarchyRepository.findByParentItemIdAndChildItemId(any(), any()))
        .thenAnswer(
            invocation -> {
              BacklogHierarchy hierarchy = store.get(invocation.getArgument(1));
              return hierarchy != null && hierarchy.getParentItemId().equals(invocation.getArgument(0))
                  ? Optional.of(hierarchy)
                  : Optional.empty();
            });
    org.mockito.Mockito.doAnswer(
            invocation -> {
              BacklogHierarchy hierarchy = invocation.getArgument(0);
              store.remove(hierarchy.getChildItemId());
              return null;
            })
        .when(hierarchyRepository)
        .delete(any(BacklogHierarchy.class));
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

  private RemoveBacklogHierarchyCommand command(long parentId, long childId, SnowflakeId actor) {
    return RemoveBacklogHierarchyCommand.builder()
        .parentItemId(SnowflakeId.of(parentId))
        .childItemId(SnowflakeId.of(childId))
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("関係が存在する状態で解除したとき、関係が削除され子のサブツリーのlevelが再計算されること")
  void shouldRemoveAndRecalculateLevels() {
    givenItem(1L);
    givenRelation(1L, 2L, 2);
    givenRelation(2L, 3L, 3);

    service.execute(command(1L, 2L, MEMBER_ID));

    assertThat(store).doesNotContainKey(SnowflakeId.of(2L));
    assertThat(store.get(SnowflakeId.of(3L)).getLevel()).isEqualTo(2);
  }

  @Test
  @DisplayName("関係が存在しないとき、解除が拒否されること")
  void shouldRejectWhenRelationNotFound() {
    givenItem(1L);

    assertThatThrownBy(() -> service.execute(command(1L, 2L, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("操作者がチームメンバーでないとき、解除が拒否されること")
  void shouldDenyNonMember() {
    givenItem(1L);
    givenRelation(1L, 2L, 2);

    assertThatThrownBy(() -> service.execute(command(1L, 2L, OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    assertThat(store).containsKey(SnowflakeId.of(2L));
  }
}
