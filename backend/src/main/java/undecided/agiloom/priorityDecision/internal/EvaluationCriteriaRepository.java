package undecided.agiloom.priorityDecision.internal;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準（INF-PR-01）のリポジトリ。同時の定義による一意制約違反と、同時の更新による楽観ロックの失敗をサービスの中で検出するため、
 * {@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface EvaluationCriteriaRepository extends JpaRepository<EvaluationCriteria, SnowflakeId> {

  /** プロダクトに評価基準が定義済みかを返す（UC-PR-001 前置条件「評価基準が未定義であること」）。 */
  boolean existsByProductId(SnowflakeId productId);

  /** プロダクトの評価基準を返す（UC-PR-002 前置条件「評価基準が既に定義されていること」、UC-PR-003 評価基準の参照）。 */
  Optional<EvaluationCriteria> findByProductId(SnowflakeId productId);
}
