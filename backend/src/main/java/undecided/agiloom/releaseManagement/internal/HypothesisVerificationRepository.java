package undecided.agiloom.releaseManagement.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証（INF-AD-06）のリポジトリ。同時の記録による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface HypothesisVerificationRepository
    extends JpaRepository<HypothesisVerification, SnowflakeId> {

  /** リリース計画に同じ仮説名の仮説検証があるかを返す（INF-AD-06 同一性、計画ごとに判定する）。 */
  boolean existsByReleasePlanIdAndHypothesisName(SnowflakeId releasePlanId, String hypothesisName);
}
