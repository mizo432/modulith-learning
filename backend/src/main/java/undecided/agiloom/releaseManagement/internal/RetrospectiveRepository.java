package undecided.agiloom.releaseManagement.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブのリポジトリ。同時の記録による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface RetrospectiveRepository extends JpaRepository<Retrospective, SnowflakeId> {

  /** スプリントにレトロスペクティブがあるかを返す（INF-AD-08 単一性: 1 つのスプリントにレトロスペクティブは 1 つ）。 */
  boolean existsBySprintId(SnowflakeId sprintId);
}
