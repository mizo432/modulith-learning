package undecided.agiloom.requirementBacklog.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.ReleaseSliceStory;
import undecided.supporting.snowflake.SnowflakeId;

/** Release Slice Story（割り当て）リポジトリ。 */
public interface ReleaseSliceStoryRepository extends JpaRepository<ReleaseSliceStory, SnowflakeId> {

  /** Sliceの割り当て一覧を割り当て順で取得します。 */
  List<ReleaseSliceStory> findByReleaseSliceIdOrderByCreatedAtAsc(SnowflakeId releaseSliceId);

  /** 複数Sliceの割り当て一覧を取得します。 */
  List<ReleaseSliceStory> findByReleaseSliceIdIn(Collection<SnowflakeId> releaseSliceIds);

  /** Sliceとバックログ項目の割り当てを取得します。 */
  Optional<ReleaseSliceStory> findByReleaseSliceIdAndBacklogItemId(
      SnowflakeId releaseSliceId, SnowflakeId backlogItemId);

  /** 複数Sliceの中からバックログ項目の割り当てを取得します（マップ内の一意性の確認用）。 */
  Optional<ReleaseSliceStory> findByReleaseSliceIdInAndBacklogItemId(
      Collection<SnowflakeId> releaseSliceIds, SnowflakeId backlogItemId);

  /** Sliceの割り当てを全て削除します。 */
  void deleteByReleaseSliceId(SnowflakeId releaseSliceId);

  /** 複数Sliceの割り当てを全て削除します。 */
  void deleteByReleaseSliceIdIn(Collection<SnowflakeId> releaseSliceIds);
}
