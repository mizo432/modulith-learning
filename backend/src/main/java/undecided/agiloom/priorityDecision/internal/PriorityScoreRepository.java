package undecided.agiloom.priorityDecision.internal;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位スコア（INF-PR-02）のリポジトリ。同時の評価による一意制約違反と楽観ロックの失敗をサービスの中で検出するため、
 * {@code saveAndFlush} を持つ {@link JpaRepository} を継承する。
 */
interface PriorityScoreRepository extends JpaRepository<PriorityScore, SnowflakeId> {

  /** 要求項目の優先順位スコアを返す（INF-PR-02 単一性。ない場合は未評価）。 */
  Optional<PriorityScore> findByBacklogItemId(SnowflakeId backlogItemId);
}
