package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** Story Map Personaコマンドサービス（UC-BL-023、INF-BL-19）。 */
@Service
@Transactional
class StoryMapPersonaCommandService {

  private final StoryMapPersonaRepository storyMapPersonaRepository;
  private final StoryMapSupport support;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapPersonaCommandService(
      @NonNull StoryMapPersonaRepository storyMapPersonaRepository,
      @NonNull StoryMapSupport support,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapPersonaRepository = storyMapPersonaRepository;
    this.support = support;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** Story MapにPersonaを設定します。 */
  public void execute(@NonNull SetStoryMapPersonaCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  /** Story MapからPersonaを解除します。 */
  public void execute(@NonNull RemoveStoryMapPersonaCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }
}
