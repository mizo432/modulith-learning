package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.BacklogHierarchy;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ階層（INF-BL-06）のリポジトリ。 */
interface BacklogHierarchyRepository extends JpaRepository<BacklogHierarchy, SnowflakeId> {

  /** 親項目に紐づく階層関係の一覧を取得する。 */
  List<BacklogHierarchy> findByParentItemId(SnowflakeId parentItemId);

  /** 子項目に紐づく階層関係を取得する（子は親を1つだけ持つ）。 */
  Optional<BacklogHierarchy> findByChildItemId(SnowflakeId childItemId);

  /** 親項目と子項目の組み合わせで階層関係を取得する。 */
  Optional<BacklogHierarchy> findByParentItemIdAndChildItemId(
      SnowflakeId parentItemId, SnowflakeId childItemId);
}
