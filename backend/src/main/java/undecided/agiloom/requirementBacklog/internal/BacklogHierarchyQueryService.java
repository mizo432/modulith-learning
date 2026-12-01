package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

  BacklogHierarchyResponse getHierarchy(@NonNull SnowflakeId backlogItemId) {
    throw new UnsupportedOperationException("not implemented yet");
  }
}
