package undecided.agiloom.requirementBacklog.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Story（配置）リポジトリ。 */
public interface StoryMapStoryRepository extends JpaRepository<StoryMapStory, SnowflakeId> {

  /** Taskの配置一覧を表示順で取得します。 */
  List<StoryMapStory> findByTaskIdOrderByDisplayOrderAsc(SnowflakeId taskId);

  /** 複数Taskの配置一覧を取得します。 */
  List<StoryMapStory> findByTaskIdIn(Collection<SnowflakeId> taskIds);

  /** Taskとバックログ項目の配置を取得します。 */
  Optional<StoryMapStory> findByTaskIdAndBacklogItemId(SnowflakeId taskId, SnowflakeId backlogItemId);

  /** Taskの配置を全て削除します。 */
  void deleteByTaskId(SnowflakeId taskId);

  /** 複数Taskの配置を全て削除します。 */
  void deleteByTaskIdIn(Collection<SnowflakeId> taskIds);
}
