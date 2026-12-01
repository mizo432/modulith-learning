package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログアイテム間の関連付けのリポジトリ。 */
interface BacklogItemRelationRepository extends CrudRepository<BacklogItemRelation, SnowflakeId> {

  /** 関連元のアイテムに紐づく関連付けの一覧を取得する。 */
  List<BacklogItemRelation> findBySourceItemId(SnowflakeId sourceItemId);

  /** 関連先のアイテムに紐づく関連付けの一覧を取得する。 */
  List<BacklogItemRelation> findByTargetItemId(SnowflakeId targetItemId);

  /** 関連元・関連先・関連種別の組み合わせで関連付けを取得する。 */
  Optional<BacklogItemRelation> findBySourceItemIdAndTargetItemIdAndRelationType(
      SnowflakeId sourceItemId, SnowflakeId targetItemId, BacklogItemRelationType relationType);
}
