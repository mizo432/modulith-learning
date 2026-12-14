package undecided.agiloom.releaseManagement.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.supporting.snowflake.SnowflakeId;

/** デプロイ結果（INF-AD-03）のリポジトリ。リリースノートのリポジトリと同じく {@link JpaRepository} を継承する。 */
interface DeployResultRepository extends JpaRepository<DeployResult, SnowflakeId> {}
