package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** リスク評価結果（INF-PR-04）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class RiskAssessmentCommandController {

  private final EvaluateRiskCommandService evaluateRiskCommandService;

  RiskAssessmentCommandController(EvaluateRiskCommandService evaluateRiskCommandService) {
    this.evaluateRiskCommandService = evaluateRiskCommandService;
  }

  /**
   * 要求項目（バックログアイテム）のリスクを評価し、200 で保存したリスク評価結果を返す（UC-PR-006、基本フロー7 の完了は 200 の応答で
   * 表す）。要求項目ごとに評価結果は 1 つのため、初めての評価と評価し直しを同じ PUT で扱い、本文全体で置き換える
   * （docs/plans/issue-1021-plan.md M7）。同時の評価はサーバー側の version と一意制約で検出するため、本文に version は持たない。
   */
  @PutMapping("/api/v1/backlog-items/{backlogItemId}/risk-assessment")
  public ResponseEntity<RiskAssessmentResponse> evaluateRisk(
      @PathVariable String backlogItemId, @Valid @RequestBody EvaluateRiskRequest request) {
    return ResponseEntity.ok(
        RiskAssessmentResponse.from(
            evaluateRiskCommandService.execute(request.toCommand(RequestIds.of(backlogItemId)))));
  }
}
