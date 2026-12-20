package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 優先順位の計算のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class PriorityCalculationCommandController {

  private final CalculatePriorityCommandService calculatePriorityCommandService;

  PriorityCalculationCommandController(
      CalculatePriorityCommandService calculatePriorityCommandService) {
    this.calculatePriorityCommandService = calculatePriorityCommandService;
  }

  /**
   * スクラムチームの要求項目の優先順位を計算し、200 で計算結果を返す（UC-PR-008 基本フロー2〜5。完了は 200 の応答で表す）。計算は
   * 実行のたびに結果と計算日時を記録し直す操作のため POST にする（docs/plans/issue-1023-plan.md D1）。
   */
  @PostMapping("/api/v1/scrum-teams/{scrumTeamId}/priority-calculations")
  public ResponseEntity<PriorityCalculationResponse> calculatePriority(
      @PathVariable String scrumTeamId, @Valid @RequestBody CalculatePriorityRequest request) {
    return ResponseEntity.ok(
        PriorityCalculationResponse.from(
            calculatePriorityCommandService.execute(
                request.toCommand(RequestIds.of(scrumTeamId)))));
  }
}
