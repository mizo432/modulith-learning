package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.supporting.snowflake.SnowflakeId;

/** デプロイ結果（INF-AD-03）のリポジトリ。リリースノートのリポジトリと同じく {@link JpaRepository} を継承する。 */
interface DeployResultRepository extends JpaRepository<DeployResult, SnowflakeId> {

  /** 一覧の参照（UC-AD-008）。作成日時の降順、同じ時刻なら ID の降順で、毎回同じ順に返す。 */
  List<DeployResult> findAllByOrderByCreatedAtDescIdDesc();
}
