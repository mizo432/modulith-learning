package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** Story Map Taskコマンドサービス（UC-BL-023 第1段）。 */
@Service
@Transactional
class StoryMapTaskCommandService {

  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapActivityRepository storyMapActivityRepository;
  private final StoryMapSupport support;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapTaskCommandService(
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull StoryMapSupport support,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.support = support;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull AddStoryMapTaskCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull UpdateStoryMapTaskCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull DeleteStoryMapTaskCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  public void execute(@NonNull ReorderStoryMapTasksCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }
}
