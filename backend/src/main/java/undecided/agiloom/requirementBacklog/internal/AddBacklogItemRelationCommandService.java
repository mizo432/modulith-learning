package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationSet;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * バックログアイテムに関連付けを追加するコマンドサービス（UC-BL-021）。
 *
 * <p>権限はスクラムチームのメンバー全員（UC のアクターは PO と開発チーム）。関連は記録専用で、依存種別でも
 * 着手制御は行いません（Issue #825、案A）。
 */
@Service
@Transactional
class AddBacklogItemRelationCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final BacklogItemRelationRepository relationRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  AddBacklogItemRelationCommandService(
      BacklogItemRepository backlogItemRepository,
      ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      BacklogItemRelationRepository relationRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.relationRepository = relationRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  SnowflakeId execute(@NonNull AddBacklogItemRelationCommand command) {
    BacklogItem sourceItem =
        backlogItemRepository
            .findById(command.getSourceItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "BacklogItem not found: " + command.getSourceItemId()));
    BacklogItem targetItem =
        backlogItemRepository
            .findById(command.getTargetItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Related backlog item not found: " + command.getTargetItemId()));
    if (command.getSourceItemId().equals(command.getTargetItemId())) {
      throw new IllegalArgumentException("A backlog item cannot be related to itself");
    }
    if (!sourceItem.getScrumTeamId().equals(targetItem.getScrumTeamId())) {
      throw new IllegalArgumentException(
          "Relations can only be set between backlog items in the same scrum team");
    }
    ScrumTeamSubset scrumTeam =
        scrumTeamSubsetRepository
            .findById(sourceItem.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "ScrumTeam not found: " + sourceItem.getScrumTeamId()));
    if (!scrumTeam.isTeamMember(command.getActorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members can manage backlog item relations");
    }
    if (relationRepository
        .findBySourceItemIdAndTargetItemIdAndRelationType(
            command.getSourceItemId(), command.getTargetItemId(), command.getRelationType())
        .isPresent()) {
      throw new IllegalStateException("The relation already exists");
    }
    BacklogItemRelation relation =
        BacklogItemRelation.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .sourceItemId(command.getSourceItemId())
            .targetItemId(command.getTargetItemId())
            .relationType(command.getRelationType())
            .description(command.getDescription())
            .createdBy(command.getActorEmployeeId())
            .createdAt(LocalDateTime.now(clock))
            .build();
    relationRepository.save(relation);
    eventPublisher.publishEvent(
        new BacklogItemRelationSet(
            relation.getId(),
            command.getSourceItemId(),
            command.getTargetItemId(),
            command.getRelationType(),
            sourceItem.getScrumTeamId(),
            command.getActorEmployeeId(),
            LocalDateTime.now(clock)));
    return relation.getId();
  }
}
