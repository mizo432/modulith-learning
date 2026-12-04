package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Release Sliceリポジトリ。 */
public interface StoryMapReleaseSliceRepository
    extends JpaRepository<StoryMapReleaseSlice, SnowflakeId> {

  /** Story MapのSlice一覧を表示順で取得します。 */
  List<StoryMapReleaseSlice> findByStoryMapIdOrderByDisplayOrderAsc(SnowflakeId storyMapId);

  /** Story MapのSliceを全て削除します。 */
  void deleteByStoryMapId(SnowflakeId storyMapId);
}
