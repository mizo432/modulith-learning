package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 優先順位スコア（INF-PR-02）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class PriorityScoreCommandController {

  private final EvaluateValueCommandService evaluateValueCommandService;

  PriorityScoreCommandController(EvaluateValueCommandService evaluateValueCommandService) {
    this.evaluateValueCommandService = evaluateValueCommandService;
  }

  /**
   * 要求項目（バックログアイテム）の価値を評価し、200 で保存した優先順位スコアを返す（UC-PR-004）。要求項目ごとにスコアは 1 つのため、
   * 初めての評価と評価し直しを同じ PUT で扱う（docs/plans/issue-1019-plan.md D1）。同時の評価はサーバー側の version と一意制約で
   * 検出するため、本文に version は持たない。
   */
  @PutMapping("/api/v1/backlog-items/{backlogItemId}/value-score")
  public ResponseEntity<PriorityScoreResponse> evaluateValue(
      @PathVariable String backlogItemId, @Valid @RequestBody EvaluateValueRequest request) {
    return ResponseEntity.ok(
        PriorityScoreResponse.from(
            evaluateValueCommandService.execute(request.toCommand(RequestIds.of(backlogItemId)))));
  }
}
