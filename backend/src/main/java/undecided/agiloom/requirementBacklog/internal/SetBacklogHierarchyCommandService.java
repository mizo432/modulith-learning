package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogHierarchy;
import undecided.agiloom.requirementBacklog.spi.BacklogHierarchySet;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * バックログ階層設定サービス（UC-BL-011）。
 *
 * <p>親項目に対して複数の子項目を一度に関連付け、INF-BL-06（バックログ階層）へ登録します。
 * 子は親を1つだけ持ち（既に別の親がいる子は拒否）、循環する関係は設定できません。
 * 階層の深さは最大 {@link BacklogHierarchy#MAX_DEPTH} 階層までで、子のサブツリーの高さを含めて判定します。
 * 設定はスクラムチームのメンバー（PO・SM を含む）のみ可能で、同一チーム内の項目同士に限ります。
 * 設定後に EVT-BL-008「バックログ階層が設定された」を1回発行します。
 */
@Service
@Transactional
class SetBacklogHierarchyCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final BacklogHierarchyRepository hierarchyRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  SetBacklogHierarchyCommandService(
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull BacklogHierarchyRepository hierarchyRepository,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.hierarchyRepository = hierarchyRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  void execute(@NonNull SetBacklogHierarchyCommand command) {
    if (command.childItemIds().isEmpty()) {
      throw new IllegalArgumentException("At least one child item is required");
    }
    if (new HashSet<>(command.childItemIds()).size() != command.childItemIds().size()) {
      throw new IllegalArgumentException("Child items must not contain duplicates");
    }
    if (command.childItemIds().contains(command.parentItemId())) {
      throw new IllegalArgumentException("A backlog item cannot be its own child");
    }

    BacklogItem parent =
        backlogItemRepository
            .findById(command.parentItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "BacklogItem not found: " + command.parentItemId()));
    for (SnowflakeId childId : command.childItemIds()) {
      BacklogItem child =
          backlogItemRepository
              .findById(childId)
              .orElseThrow(
                  () -> new IllegalArgumentException("BacklogItem not found: " + childId));
      if (!child.getScrumTeamId().equals(parent.getScrumTeamId())) {
        throw new IllegalArgumentException(
            "Hierarchy can only be set between backlog items in the same scrum team");
      }
    }

    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(parent.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Scrum team not found: " + parent.getScrumTeamId()));
    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException(
          "Only scrum team members can set the backlog hierarchy");
    }

    int childLevel = levelOf(command.parentItemId()) + 1;
    List<SnowflakeId> toSet = new ArrayList<>();
    for (SnowflakeId childId : command.childItemIds()) {
      Optional<BacklogHierarchy> existing = hierarchyRepository.findByChildItemId(childId);
      if (existing.isPresent()) {
        if (existing.get().getParentItemId().equals(command.parentItemId())) {
          continue;
        }
        throw new IllegalStateException("The backlog item already has a parent: " + childId);
      }
      if (isAncestorOf(childId, command.parentItemId())) {
        throw new IllegalStateException("The hierarchy would create a circular reference");
      }
      if (childLevel + subtreeHeight(childId) - 1 > BacklogHierarchy.MAX_DEPTH) {
        throw new IllegalStateException(
            "The hierarchy would exceed the maximum depth of " + BacklogHierarchy.MAX_DEPTH);
      }
      toSet.add(childId);
    }

    LocalDateTime now = LocalDateTime.now(clock);
    for (SnowflakeId childId : toSet) {
      hierarchyRepository.save(
          BacklogHierarchy.builder()
              .id(snowflakeIdGenerator.nextIdValue())
              .parentItemId(command.parentItemId())
              .childItemId(childId)
              .level(childLevel)
              .createdAt(now)
              .build());
      recalculateSubtreeLevels(childId, childLevel);
    }
    if (!toSet.isEmpty()) {
      eventPublisher.publishEvent(
          new BacklogHierarchySet(
              command.parentItemId(),
              List.copyOf(toSet),
              parent.getScrumTeamId(),
              command.actorEmployeeId(),
              now));
    }
  }

  /** 項目の深さを返す（親が未設定のルート項目は1）。 */
  private int levelOf(SnowflakeId itemId) {
    return hierarchyRepository
        .findByChildItemId(itemId)
        .map(BacklogHierarchy::getLevel)
        .orElse(1);
  }

  /** ancestorId が itemId の祖先か（itemId から親リンクをたどって到達するか）を判定する。 */
  private boolean isAncestorOf(SnowflakeId ancestorId, SnowflakeId itemId) {
    Set<SnowflakeId> visited = new HashSet<>();
    SnowflakeId current = itemId;
    while (current != null && visited.add(current)) {
      if (current.equals(ancestorId)) {
        return true;
      }
      current =
          hierarchyRepository
              .findByChildItemId(current)
              .map(BacklogHierarchy::getParentItemId)
              .orElse(null);
    }
    return false;
  }

  /** 項目を頂点とするサブツリーの高さを返す（子が無ければ1）。 */
  private int subtreeHeight(SnowflakeId itemId) {
    int max = 0;
    for (BacklogHierarchy child : hierarchyRepository.findByParentItemId(itemId)) {
      max = Math.max(max, subtreeHeight(child.getChildItemId()));
    }
    return max + 1;
  }

  /** 項目の子孫の level を、項目の level を起点に再計算する。 */
  private void recalculateSubtreeLevels(SnowflakeId itemId, int itemLevel) {
    for (BacklogHierarchy child : hierarchyRepository.findByParentItemId(itemId)) {
      child.updateLevel(itemLevel + 1);
      hierarchyRepository.save(child);
      recalculateSubtreeLevels(child.getChildItemId(), itemLevel + 1);
    }
  }
}
