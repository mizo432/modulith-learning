package undecided.agiloom.outcomeAdaptation.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック対応方針のリポジトリ。同時の初回決定による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。
 */
interface ReviewFeedbackDispositionRepository
    extends JpaRepository<ReviewFeedbackDisposition, SnowflakeId> {

  /** フィードバックの対応方針を返す（フィードバックごとに 1 件だけ、INF-SR-06 単一性）。 */
  Optional<ReviewFeedbackDisposition> findByFeedbackId(SnowflakeId feedbackId);

  /** 指定したフィードバックのうち、対応方針が決定済みのものの対応方針を返す（UC-SR-009 未評価一覧の除外対象）。 */
  List<ReviewFeedbackDisposition> findByFeedbackIdIn(Collection<SnowflakeId> feedbackIds);
}
