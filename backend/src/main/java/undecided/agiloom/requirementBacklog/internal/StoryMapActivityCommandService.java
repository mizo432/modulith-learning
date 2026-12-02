package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** Story Map Activityコマンドサービス（UC-BL-023 第1段）。 */
@Service
@Transactional
class StoryMapActivityCommandService {

  private final StoryMapActivityRepository storyMapActivityRepository;
  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapSupport support;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapActivityCommandService(
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapSupport support,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.support = support;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull AddStoryMapActivityCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull UpdateStoryMapActivityCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull DeleteStoryMapActivityCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull ReorderStoryMapActivitiesCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }
}
