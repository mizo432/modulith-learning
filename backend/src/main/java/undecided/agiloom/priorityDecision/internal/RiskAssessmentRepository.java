package undecided.agiloom.priorityDecision.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リスク評価結果（INF-PR-04）のリポジトリ。同時の評価による一意制約違反と楽観ロックの失敗をサービスの中で検出するため、
 * {@code saveAndFlush} を持つ {@link JpaRepository} を継承する。
 */
interface RiskAssessmentRepository extends JpaRepository<RiskAssessment, SnowflakeId> {

  /** 要求項目のリスク評価結果を返す（要求項目ごとに 1 つ、docs/plans/issue-1021-plan.md M7。ない場合は未評価）。 */
  Optional<RiskAssessment> findByBacklogItemId(SnowflakeId backlogItemId);

  /** 指定した要求項目のリスク評価結果をまとめて返す（UC-PR-008 優先順位の計算。要求項目ごとに照会しない）。ない要求項目の行は含まない。 */
  List<RiskAssessment> findByBacklogItemIdIn(Collection<SnowflakeId> backlogItemIds);
}
