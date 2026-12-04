package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogHierarchy;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ階層参照サービス（UC-BL-011）。 */
@Service
@Transactional(readOnly = true)
class BacklogHierarchyQueryService {

  private final BacklogItemRepository backlogItemRepository;
  private final BacklogHierarchyRepository hierarchyRepository;

  BacklogHierarchyQueryService(
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull BacklogHierarchyRepository hierarchyRepository) {
    this.backlogItemRepository = backlogItemRepository;
    this.hierarchyRepository = hierarchyRepository;
  }

  /**
   * 項目の階層（親・子）を返す。
   *
   * @param backlogItemId 対象のバックログ項目ID
   * @return 親（未設定なら null）と子一覧を含む階層情報
   */
  BacklogHierarchyResponse getHierarchy(@NonNull SnowflakeId backlogItemId) {
    BacklogHierarchyEntry parent = null;
    Optional<BacklogHierarchy> parentRelation = hierarchyRepository.findByChildItemId(backlogItemId);
    if (parentRelation.isPresent()) {
      BacklogHierarchy relation = parentRelation.get();
      parent =
          BacklogHierarchyEntry.builder()
              .itemId(relation.getParentItemId())
              .title(titleOf(relation.getParentItemId()))
              .level(relation.getLevel() - 1)
              .build();
    }
    List<BacklogHierarchyEntry> children =
        hierarchyRepository.findByParentItemId(backlogItemId).stream()
            .map(
                relation ->
                    BacklogHierarchyEntry.builder()
                        .itemId(relation.getChildItemId())
                        .title(titleOf(relation.getChildItemId()))
                        .level(relation.getLevel())
                        .build())
            .toList();
    return BacklogHierarchyResponse.builder()
        .backlogItemId(backlogItemId)
        .parent(parent)
        .children(children)
        .build();
  }

  private @Nullable String titleOf(SnowflakeId itemId) {
    return backlogItemRepository.findById(itemId).map(BacklogItem::getTitle).orElse(null);
  }
}
