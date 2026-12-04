package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeHistory;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map変更履歴リポジトリ（INF-BL-21）。 */
interface StoryMapChangeHistoryRepository extends JpaRepository<StoryMapChangeHistory, SnowflakeId> {

  /** マップの変更履歴を変更日時の新しい順に返します。 */
  List<StoryMapChangeHistory> findByStoryMapIdOrderByChangedAtDescIdDesc(SnowflakeId storyMapId);

  /** マップの変更履歴をすべて削除します（マップ削除時のカスケード）。 */
  void deleteByStoryMapId(SnowflakeId storyMapId);
}
