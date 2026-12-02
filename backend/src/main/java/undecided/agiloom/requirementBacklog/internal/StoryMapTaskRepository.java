package undecided.agiloom.requirementBacklog.internal;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Taskリポジトリ。 */
public interface StoryMapTaskRepository extends JpaRepository<StoryMapTask, SnowflakeId> {

  /** ActivityのTask一覧を表示順で取得します。 */
  List<StoryMapTask> findByActivityIdOrderByDisplayOrderAsc(SnowflakeId activityId);

  /** 複数ActivityのTask一覧を取得します。 */
  List<StoryMapTask> findByActivityIdIn(Collection<SnowflakeId> activityIds);

  /** ActivityのTaskを全て削除します。 */
  void deleteByActivityId(SnowflakeId activityId);

  /** 複数ActivityのTaskを全て削除します。 */
  void deleteByActivityIdIn(Collection<SnowflakeId> activityIds);
}
