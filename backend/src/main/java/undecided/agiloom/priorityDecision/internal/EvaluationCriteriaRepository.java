package undecided.agiloom.priorityDecision.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準（INF-PR-01）のリポジトリ。同時の定義による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface EvaluationCriteriaRepository extends JpaRepository<EvaluationCriteria, SnowflakeId> {

  /** プロダクトに評価基準が定義済みかを返す（UC-PR-001 前置条件「評価基準が未定義であること」）。 */
  boolean existsByProductId(SnowflakeId productId);
}
