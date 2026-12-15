package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証（INF-AD-06）のリポジトリ。同時の記録による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。各メソッドの用途はメソッドの Javadoc に書く。
 */
interface HypothesisVerificationRepository
    extends JpaRepository<HypothesisVerification, SnowflakeId> {

  /** リリース計画に同じ仮説名の仮説検証があるかを返す（INF-AD-06 同一性、計画ごとに判定する）。 */
  boolean existsByReleasePlanIdAndHypothesisName(SnowflakeId releasePlanId, String hypothesisName);

  /** リリース計画に属する仮説検証を ID で返す。計画の下のパスで指定された仮説検証を特定するため、別の計画に属する仮説検証は返さない。 */
  Optional<HypothesisVerification> findByIdAndReleasePlanId(
      SnowflakeId id, SnowflakeId releasePlanId);

  /** 一覧の参照（UC-AD-014）。作成日時の降順、同じ時刻なら ID の降順で、毎回同じ順に返す。 */
  List<HypothesisVerification> findAllByOrderByCreatedAtDescIdDesc();
}
