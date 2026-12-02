package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** Story Map Story（配置）コマンドサービス（UC-BL-023 第1段）。 */
@Service
@Transactional
class StoryMapStoryCommandService {

  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapActivityRepository storyMapActivityRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final StoryMapSupport support;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapStoryCommandService(
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull StoryMapSupport support,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.backlogItemRepository = backlogItemRepository;
    this.support = support;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull PlaceStoryMapStoryCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull MoveStoryMapStoryCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull RemoveStoryMapStoryCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull ReorderStoryMapStoriesCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }
}
