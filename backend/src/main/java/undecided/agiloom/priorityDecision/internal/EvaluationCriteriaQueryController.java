package undecided.agiloom.priorityDecision.internal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 評価基準（INF-PR-01）の参照 API（UC-PR-003 評価基準を参照する）。
 *
 * <p>参照は UC-PR-003 の関連アクター（ACT-01・ACT-02・ACT-05）の全員に許す（制約1「全ユーザーが参照できる」）ため、操作者を受け取らず、
 * プロダクトでの役割も判定しない（docs/plans/issue-1018-plan.md N2）。
 */
@RestController
class EvaluationCriteriaQueryController {

  private final EvaluationCriteriaQueryService evaluationCriteriaQueryService;

  EvaluationCriteriaQueryController(EvaluationCriteriaQueryService evaluationCriteriaQueryService) {
    this.evaluationCriteriaQueryService = evaluationCriteriaQueryService;
  }

  /**
   * プロダクトの評価基準を 200 で返す（基本フロー3）。評価基準はプロダクトごとに 1 つのため、定義・更新と同じプロダクトの下のパスにする。
   * 評価基準が定義されていなければ 404 とする（代替フロー3a）。
   */
  @GetMapping("/api/v1/products/{productId}/evaluation-criteria")
  public ResponseEntity<EvaluationCriteriaResponse> getEvaluationCriteria(
      @PathVariable String productId) {
    return ResponseEntity.ok(
        EvaluationCriteriaResponse.from(
            evaluationCriteriaQueryService.getByProductId(RequestIds.of(productId))));
  }
}
