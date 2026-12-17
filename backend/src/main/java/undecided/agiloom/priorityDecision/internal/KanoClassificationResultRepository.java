package undecided.agiloom.priorityDecision.internal;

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
}
