package undecided.agiloom.priorityDecision.internal;

import java.util.Collection;
import java.util.List;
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

  /** 指定した要求項目の優先順位スコアをまとめて返す（UC-PR-008 優先順位の計算。要求項目ごとに照会しない）。ない要求項目の行は含まない。 */
  List<PriorityScore> findByBacklogItemIdIn(Collection<SnowflakeId> backlogItemIds);
}
