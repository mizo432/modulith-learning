package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.BacklogHierarchy;
import undecided.agiloom.requirementBacklog.spi.BacklogHierarchySet;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("SetBacklogHierarchyCommandServiceの単体テスト（UC-BL-011）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SetBacklogHierarchyCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId OTHER_TEAM_ID = SnowflakeId.of(20L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);

  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private BacklogHierarchyRepository hierarchyRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  /** childItemId をキーにしたインメモリの階層ストア。 */
  private final Map<SnowflakeId, BacklogHierarchy> store = new HashMap<>();

  private SetBacklogHierarchyCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new SetBacklogHierarchyCommandService(
            backlogItemRepository,
            scrumTeamSubsetRepository,
            hierarchyRepository,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    AtomicLong seq = new AtomicLong(1000L);
    when(snowflakeIdGenerator.nextIdValue())
        .thenAnswer(invocation -> SnowflakeId.of(seq.incrementAndGet()));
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
  }

  private void givenItem(long id, SnowflakeId teamId) {
    BacklogItem item =
        BacklogItem.builder()
            .id(SnowflakeId.of(id))
            .title("項目" + id)
            .creatorName("作成者")
            .scrumTeamId(teamId)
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

  private SetBacklogHierarchyCommand command(long parentId, List<Long> childIds, SnowflakeId actor) {
    return SetBacklogHierarchyCommand.builder()
        .parentItemId(SnowflakeId.of(parentId))
        .childItemIds(childIds.stream().map(SnowflakeId::of).toList())
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーが親と子を指定して階層を設定したとき、関係が保存されlevelが親の深さ+1になりEVT-BL-008が発行されること")
  void shouldSetHierarchyWithLevelAndEvent() {
    givenItem(1L, TEAM_ID);
    givenItem(2L, TEAM_ID);

    service.execute(command(1L, List.of(2L), MEMBER_ID));

    BacklogHierarchy saved = store.get(SnowflakeId.of(2L));
    assertThat(saved).isNotNull();
    assertThat(saved.getParentItemId()).isEqualTo(SnowflakeId.of(1L));
    assertThat(saved.getLevel()).isEqualTo(2);

    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    assertThat(eventCaptor.getValue()).isInstanceOf(BacklogHierarchySet.class);
    BacklogHierarchySet event = (BacklogHierarchySet) eventCaptor.getValue();
    assertThat(event.parentItemId()).isEqualTo(SnowflakeId.of(1L));
    assertThat(event.childItemIds()).containsExactly(SnowflakeId.of(2L));
    assertThat(event.scrumTeamId()).isEqualTo(TEAM_ID);
    assertThat(event.actorEmployeeId()).isEqualTo(MEMBER_ID);
    assertThat(event.occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("複数の子を一度に設定したとき、全ての関係が保存されイベントが1回発行されること")
  void shouldSetMultipleChildrenWithSingleEvent() {
    givenItem(1L, TEAM_ID);
    givenItem(2L, TEAM_ID);
    givenItem(3L, TEAM_ID);

    service.execute(command(1L, List.of(2L, 3L), MEMBER_ID));

    assertThat(store.get(SnowflakeId.of(2L)).getLevel()).isEqualTo(2);
    assertThat(store.get(SnowflakeId.of(3L)).getLevel()).isEqualTo(2);
    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher, times(1)).publishEvent(eventCaptor.capture());
    BacklogHierarchySet event = (BacklogHierarchySet) eventCaptor.getValue();
    assertThat(event.childItemIds())
        .containsExactly(SnowflakeId.of(2L), SnowflakeId.of(3L));
  }

  @Test
  @DisplayName("子が既に別の親を持つとき、設定が拒否されること")
  void shouldRejectWhenChildAlreadyHasAnotherParent() {
    givenItem(1L, TEAM_ID);
    givenItem(2L, TEAM_ID);
    givenRelation(9L, 2L, 2);

    assertThatThrownBy(() -> service.execute(command(1L, List.of(2L), MEMBER_ID)))
        .isInstanceOf(IllegalStateException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("子が親の祖先であるとき、循環として設定が拒否されること")
  void shouldRejectCircularHierarchy() {
    givenItem(1L, TEAM_ID);
    givenItem(2L, TEAM_ID);
    givenItem(3L, TEAM_ID);
    givenRelation(1L, 2L, 2);
    givenRelation(2L, 3L, 3);

    assertThatThrownBy(() -> service.execute(command(3L, List.of(1L), MEMBER_ID)))
        .isInstanceOf(IllegalStateException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("自分自身を子に指定したとき、設定が拒否されること")
  void shouldRejectSelfAsChild() {
    givenItem(1L, TEAM_ID);

    assertThatThrownBy(() -> service.execute(command(1L, List.of(1L), MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("親と子が異なるスクラムチームのとき、設定が拒否されること")
  void shouldRejectCrossTeamChild() {
    givenItem(1L, TEAM_ID);
    givenItem(2L, OTHER_TEAM_ID);

    assertThatThrownBy(() -> service.execute(command(1L, List.of(2L), MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("操作者がチームメンバーでないとき、設定が拒否されること")
  void shouldDenyNonMember() {
    givenItem(1L, TEAM_ID);
    givenItem(2L, TEAM_ID);

    assertThatThrownBy(() -> service.execute(command(1L, List.of(2L), OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("設定後の深さが5を超えるとき、設定が拒否されること")
  void shouldRejectWhenDepthExceedsMax() {
    givenItem(4L, TEAM_ID);
    givenItem(6L, TEAM_ID);
    givenRelation(1L, 2L, 2);
    givenRelation(2L, 3L, 3);
    givenRelation(3L, 4L, 4);
    givenRelation(6L, 7L, 2);

    // 親(深さ4) + 子(深さ5) + 子の子(深さ6) で上限5を超える
    assertThatThrownBy(() -> service.execute(command(4L, List.of(6L), MEMBER_ID)))
        .isInstanceOf(IllegalStateException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("子にサブツリーがある状態で親の下へ設定したとき、サブツリーのlevelが再計算されること")
  void shouldRecalculateSubtreeLevels() {
    givenItem(1L, TEAM_ID);
    givenItem(2L, TEAM_ID);
    givenRelation(2L, 3L, 2);

    service.execute(command(1L, List.of(2L), MEMBER_ID));

    assertThat(store.get(SnowflakeId.of(2L)).getLevel()).isEqualTo(2);
    assertThat(store.get(SnowflakeId.of(3L)).getLevel()).isEqualTo(3);
  }
}
