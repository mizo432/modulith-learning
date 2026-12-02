package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Mapクエリサービス（UC-BL-023 第1段）。 */
@Service
@Transactional(readOnly = true)
class StoryMapQueryService {

  private final StoryMapRepository storyMapRepository;
  private final StoryMapActivityRepository storyMapActivityRepository;
  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapStoryRepository storyMapStoryRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final StoryMapSupport support;

  StoryMapQueryService(
      @NonNull StoryMapRepository storyMapRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull StoryMapSupport support) {
    this.storyMapRepository = storyMapRepository;
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.backlogItemRepository = backlogItemRepository;
    this.support = support;
  }

  /** チームのStory Map一覧を取得します。参照権限が必要です。 */
  public List<StoryMap> findMaps(@NonNull SnowflakeId scrumTeamId, @NonNull SnowflakeId actorEmployeeId) {
    throw new UnsupportedOperationException("not implemented yet");
  }

  /** Story Mapのツリーを取得します。参照権限が必要です。 */
  public StoryMapTreeData getTree(@NonNull SnowflakeId storyMapId, @NonNull SnowflakeId actorEmployeeId) {
    throw new UnsupportedOperationException("not implemented yet");
  }
}
