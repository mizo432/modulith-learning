package undecided.agiloom.priorityDecision.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.supporting.snowflake.SnowflakeId;

/** 評価基準（INF-PR-01）の参照サービス。各メソッドの用途はメソッドの Javadoc に書く。 */
@Service
@Transactional(readOnly = true)
class EvaluationCriteriaQueryService {

  private final EvaluationCriteriaRepository evaluationCriteriaRepository;

  EvaluationCriteriaQueryService(EvaluationCriteriaRepository evaluationCriteriaRepository) {
    this.evaluationCriteriaRepository = evaluationCriteriaRepository;
  }

  /** ID で評価基準を返す。評価基準のコマンド API が保存した評価基準を読み直して応答にするために使う。 */
  Optional<EvaluationCriteria> findById(SnowflakeId id) {
    return evaluationCriteriaRepository.findById(id);
  }
}
