package undecided.agiloom.priorityDecision.internal;

import java.util.Collection;
import java.util.List;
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

  /** 指定した要求項目のコスト見積りをまとめて返す（UC-PR-008 優先順位の計算。要求項目ごとに照会しない）。ない要求項目の行は含まない。 */
  List<CostEstimate> findByBacklogItemIdIn(Collection<SnowflakeId> backlogItemIds);
}
