package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 未決定事項リポジトリ。
 */
public interface UndecidedItemRepository extends JpaRepository<UndecidedItem, SnowflakeId> {

  /**
   * スクラムチームIDで未決定事項一覧を作成日時の降順で取得します。
   *
   * @param scrumTeamId スクラムチームID
   * @return 未決定事項一覧
   */
  @Query(
      "SELECT u FROM UndecidedItem u WHERE u.scrumTeamId = :scrumTeamId ORDER BY u.createdAt DESC")
  List<UndecidedItem> findByScrumTeamId(@Param("scrumTeamId") SnowflakeId scrumTeamId);
}
