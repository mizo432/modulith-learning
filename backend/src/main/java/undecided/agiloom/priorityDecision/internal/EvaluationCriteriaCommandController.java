package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.supporting.snowflake.SnowflakeId;

/** 評価基準（INF-PR-01）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class EvaluationCriteriaCommandController {

  private final DefineEvaluationCriteriaCommandService defineEvaluationCriteriaCommandService;
  private final EvaluationCriteriaQueryService evaluationCriteriaQueryService;

  EvaluationCriteriaCommandController(
      DefineEvaluationCriteriaCommandService defineEvaluationCriteriaCommandService,
      EvaluationCriteriaQueryService evaluationCriteriaQueryService) {
    this.defineEvaluationCriteriaCommandService = defineEvaluationCriteriaCommandService;
    this.evaluationCriteriaQueryService = evaluationCriteriaQueryService;
  }

  /**
   * プロダクトに評価基準を定義し、201 で定義済みの評価基準を返す（UC-PR-001）。評価基準はプロダクトごとに 1 つのため、プロダクトの
   * 下のパスにする。
   */
  @PostMapping("/api/v1/products/{productId}/evaluation-criteria")
  public ResponseEntity<EvaluationCriteriaResponse> defineEvaluationCriteria(
      @PathVariable String productId,
      @Valid @RequestBody DefineEvaluationCriteriaRequest request) {
    SnowflakeId id =
        defineEvaluationCriteriaCommandService.execute(request.toCommand(RequestIds.of(productId)));
    EvaluationCriteria criteria = evaluationCriteriaQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED).body(EvaluationCriteriaResponse.from(criteria));
  }
}
