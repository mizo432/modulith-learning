package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Mapリポジトリ。 */
public interface StoryMapRepository extends JpaRepository<StoryMap, SnowflakeId> {

  /** スクラムチームのStory Map一覧を作成順で取得します。 */
  List<StoryMap> findByScrumTeamIdOrderByCreatedAtAsc(SnowflakeId scrumTeamId);

  List<StoryMap> findBySeriesIdOrderByCreatedAtAsc(SnowflakeId seriesId);
}
