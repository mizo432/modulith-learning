package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** コスト見積り（INF-PR-05）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class CostEstimateCommandController {

  private final EstimateCostCommandService estimateCostCommandService;

  CostEstimateCommandController(EstimateCostCommandService estimateCostCommandService) {
    this.estimateCostCommandService = estimateCostCommandService;
  }

  /**
   * 要求項目（バックログアイテム）のコストを見積もり、200 で保存したコスト見積りを返す（UC-PR-007、基本フロー6 の完了は 200 の応答で
   * 表す）。要求項目ごとに見積りは 1 つのため、初めての見積もりと見積もり直しを同じ PUT で扱い、本文全体で置き換える
   * （docs/plans/issue-1022-plan.md M6・M10）。同時の見積もりはサーバー側の version と一意制約で検出するため、本文に version は
   * 持たない。
   */
  @PutMapping("/api/v1/backlog-items/{backlogItemId}/cost-estimate")
  public ResponseEntity<CostEstimateResponse> estimateCost(
      @PathVariable String backlogItemId, @Valid @RequestBody EstimateCostRequest request) {
    return ResponseEntity.ok(
        CostEstimateResponse.from(
            estimateCostCommandService.execute(request.toCommand(RequestIds.of(backlogItemId)))));
  }
}
