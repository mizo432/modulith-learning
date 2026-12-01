package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログアイテムの関連付けを取得するクエリサービス（UC-BL-021）。 */
@Service
@Transactional(readOnly = true)
class BacklogItemRelationQueryService {

  private final BacklogItemRepository backlogItemRepository;
  private final BacklogItemRelationRepository relationRepository;

  BacklogItemRelationQueryService(
      BacklogItemRepository backlogItemRepository,
      BacklogItemRelationRepository relationRepository) {
    this.backlogItemRepository = backlogItemRepository;
    this.relationRepository = relationRepository;
  }

  BacklogItemRelationsResponse getRelations(@NonNull SnowflakeId backlogItemId) {
    throw new UnsupportedOperationException("not implemented yet");
  }
}
