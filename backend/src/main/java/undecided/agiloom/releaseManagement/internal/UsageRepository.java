package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.supporting.snowflake.SnowflakeId;

/** 利用状況（INF-AD-04）のリポジトリ。 */
interface UsageRepository extends JpaRepository<Usage, SnowflakeId> {

  /** 同じ機能名・測定期間の利用状況があるか（INF-AD-04 の単一性・同一性）。 */
  boolean existsByFeatureNameAndPeriodStartAndPeriodEnd(
      String featureName, LocalDate periodStart, LocalDate periodEnd);

  /** 一覧の参照。作成日時の降順、同じ時刻なら ID の降順で、毎回同じ順に返す。 */
  List<Usage> findAllByOrderByCreatedAtDescIdDesc();
}
