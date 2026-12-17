package undecided.agiloom.priorityDecision.internal;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * コスト見積り（INF-PR-05）のリポジトリ。同時の見積もりによる一意制約違反と楽観ロックの失敗をサービスの中で検出するため、
 * {@code saveAndFlush} を持つ {@link JpaRepository} を継承する。
 */
interface CostEstimateRepository extends JpaRepository<CostEstimate, SnowflakeId> {

  /** 要求項目のコスト見積りを返す（要求項目ごとに 1 つ、docs/plans/issue-1022-plan.md M10。ない場合は未見積もり）。 */
  Optional<CostEstimate> findByBacklogItemId(SnowflakeId backlogItemId);
}
