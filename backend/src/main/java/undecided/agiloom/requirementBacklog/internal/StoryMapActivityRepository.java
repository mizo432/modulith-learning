package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Activityリポジトリ。 */
public interface StoryMapActivityRepository extends JpaRepository<StoryMapActivity, SnowflakeId> {

  /** Story MapのActivity一覧を表示順で取得します。 */
  List<StoryMapActivity> findByStoryMapIdOrderByDisplayOrderAsc(SnowflakeId storyMapId);

  /** Story MapのActivityを全て削除します。 */
  void deleteByStoryMapId(SnowflakeId storyMapId);
}
