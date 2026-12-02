package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import undecided.agiloom.requirementBacklog.spi.Decision;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 意思決定リポジトリ。
 */
public interface DecisionRepository extends JpaRepository<Decision, SnowflakeId> {

  /**
   * スクラムチームIDで意思決定一覧を作成日時の降順で取得します。
   *
   * @param scrumTeamId スクラムチームID
   * @return 意思決定一覧
   */
  @Query(
      "SELECT d FROM Decision d WHERE d.scrumTeamId = :scrumTeamId ORDER BY d.createdAt DESC")
  List<Decision> findByScrumTeamId(@Param("scrumTeamId") SnowflakeId scrumTeamId);
}
