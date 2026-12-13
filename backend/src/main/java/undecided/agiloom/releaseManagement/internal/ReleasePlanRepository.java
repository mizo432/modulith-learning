package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

interface ReleasePlanRepository extends CrudRepository<ReleasePlan, SnowflakeId> {

  boolean existsByProductIdAndNameAndTargetVersion(
      SnowflakeId productId, String name, String targetVersion);

  /** 更新時の重複判定（UC-AD-002）。同じプロダクトで、指定した計画以外にリリース名と対象バージョンが同じ計画があるかを返す。 */
  boolean existsByProductIdAndNameAndTargetVersionAndIdNot(
      SnowflakeId productId, String name, String targetVersion, SnowflakeId id);

  /** 一覧の参照（UC-AD-003）。作成日時の降順、同じ時刻なら ID の降順で、毎回同じ順に返す。 */
  List<ReleasePlan> findAllByOrderByCreatedAtDescIdDesc();
}
