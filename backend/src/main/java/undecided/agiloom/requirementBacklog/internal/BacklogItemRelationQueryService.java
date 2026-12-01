package undecided.agiloom.requirementBacklog.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログアイテムの関連付けを取得するクエリサービス（UC-BL-021）。
 *
 * <p>この項目が関連元のものと関連先のものを合わせ、作成順に返します。
 */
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
    List<BacklogItemRelationResponse> relations = new ArrayList<>();
    relationRepository
        .findBySourceItemId(backlogItemId)
        .forEach(relation -> relations.add(toResponse(relation, relation.getTargetItemId(), true)));
    relationRepository
        .findByTargetItemId(backlogItemId)
        .forEach(
            relation -> relations.add(toResponse(relation, relation.getSourceItemId(), false)));
    relations.sort(Comparator.comparing(BacklogItemRelationResponse::getCreatedAt));
    return BacklogItemRelationsResponse.builder()
        .backlogItemId(backlogItemId)
        .relations(relations)
        .build();
  }

  private BacklogItemRelationResponse toResponse(
      BacklogItemRelation relation, SnowflakeId relatedItemId, boolean outgoing) {
    // 相手項目が削除済みの場合はタイトルなしとし、一覧全体を失敗させない
    String relatedItemTitle =
        backlogItemRepository.findById(relatedItemId).map(BacklogItem::getTitle).orElse(null);
    return BacklogItemRelationResponse.builder()
        .relationId(relation.getId())
        .relatedItemId(relatedItemId)
        .relatedItemTitle(relatedItemTitle)
        .relationType(relation.getRelationType())
        .relationTypeLabel(relation.getRelationType().label())
        .description(relation.getDescription())
        .outgoing(outgoing)
        .createdAt(relation.getCreatedAt())
        .build();
  }
}
