package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** バックログ階層設定サービス（UC-BL-011）。 */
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
    throw new UnsupportedOperationException("not implemented yet");
  }
}
