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

  /**
   * プロダクトの評価基準を返す（UC-PR-003 評価基準を参照する）。参照は全ユーザーに許す（UC-PR-003 制約1）ため、操作者を受け取らず
   * 役割も判定しない。
   *
   * @throws jakarta.persistence.EntityNotFoundException プロダクトに評価基準が定義されていない場合（代替フロー3a）
   */
  EvaluationCriteria getByProductId(SnowflakeId productId) {
    return evaluationCriteriaRepository
        .findByProductId(productId)
        .orElseThrow(() -> NotFoundExceptions.evaluationCriteriaOf(productId));
  }
}
