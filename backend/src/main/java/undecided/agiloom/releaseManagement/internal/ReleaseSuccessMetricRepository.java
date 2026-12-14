package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標（INF-AD-05）のリポジトリ。同時の定義による一意制約違反と、同時の更新による楽観ロックの失敗をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface ReleaseSuccessMetricRepository extends JpaRepository<ReleaseSuccessMetric, SnowflakeId> {

  /** リリース計画に同じ指標名の成功指標があるかを返す（INF-AD-05 同一性、計画ごとに判定する）。 */
  boolean existsByReleasePlanIdAndName(SnowflakeId releasePlanId, String name);

  /** リリース計画に属する成功指標を ID で返す。計画の下のパスで指定された指標を特定するため、別の計画に属する指標は返さない。 */
  Optional<ReleaseSuccessMetric> findByIdAndReleasePlanId(SnowflakeId id, SnowflakeId releasePlanId);

  /** 一覧の参照（UC-AD-012）。作成日時の降順、同じ時刻なら ID の降順で、毎回同じ順に返す。 */
  List<ReleaseSuccessMetric> findAllByOrderByCreatedAtDescIdDesc();
}
