package undecided.agiloom.releaseManagement.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノートのリポジトリ。同時の作成による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface ReleaseNoteRepository extends JpaRepository<ReleaseNote, SnowflakeId> {

  /** リリース計画にリリースノートがあるかを返す（INF-AD-02 単一性: 1 リリースにリリースノートは 1 つ）。 */
  boolean existsByReleasePlanId(SnowflakeId releasePlanId);
}
