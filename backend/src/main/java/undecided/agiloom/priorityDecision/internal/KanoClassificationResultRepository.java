package undecided.agiloom.priorityDecision.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano 分類結果（INF-PR-03）のリポジトリ。同時の分類による一意制約違反と楽観ロックの失敗をサービスの中で検出するため、
 * {@code saveAndFlush} を持つ {@link JpaRepository} を継承する。
 */
interface KanoClassificationResultRepository
    extends JpaRepository<KanoClassificationResult, SnowflakeId> {

  /** 要求項目の Kano 分類結果を返す（INF-PR-03 単一性。ない場合は未分類）。 */
  Optional<KanoClassificationResult> findByBacklogItemId(SnowflakeId backlogItemId);

  /** 指定した要求項目のKano 分類結果をまとめて返す（UC-PR-008 優先順位の計算。要求項目ごとに照会しない）。ない要求項目の行は含まない。 */
  List<KanoClassificationResult> findByBacklogItemIdIn(Collection<SnowflakeId> backlogItemIds);
}
