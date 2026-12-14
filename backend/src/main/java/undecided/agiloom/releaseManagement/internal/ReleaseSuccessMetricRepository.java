package undecided.agiloom.releaseManagement.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標（INF-AD-05）のリポジトリ。同時の定義による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface ReleaseSuccessMetricRepository extends JpaRepository<ReleaseSuccessMetric, SnowflakeId> {

  /** リリース計画に同じ指標名の成功指標があるかを返す（INF-AD-05 同一性、計画ごとに判定する）。 */
  boolean existsByReleasePlanIdAndName(SnowflakeId releasePlanId, String name);
}
