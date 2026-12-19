package undecided.agiloom.qualityVerification.internal;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done（INF-QL-01）のリポジトリ。同時の定義による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface DefinitionOfDoneRepository extends JpaRepository<DefinitionOfDone, SnowflakeId> {

  /** スクラムチームに DoD が定義済みかを返す（チームごとに 1 つ、docs/plans/issue-1033-plan.md D1）。 */
  boolean existsByScrumTeamId(SnowflakeId scrumTeamId);

  /** スクラムチームの DoD を返す（UC-QL-002 の更新対象。チームごとに 1 つ）。 */
  Optional<DefinitionOfDone> findByScrumTeamId(SnowflakeId scrumTeamId);
}
