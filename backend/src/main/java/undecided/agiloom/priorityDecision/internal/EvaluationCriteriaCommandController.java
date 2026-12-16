package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.supporting.snowflake.SnowflakeId;

/** 評価基準（INF-PR-01）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class EvaluationCriteriaCommandController {

  private final DefineEvaluationCriteriaCommandService defineEvaluationCriteriaCommandService;
  private final UpdateEvaluationCriteriaCommandService updateEvaluationCriteriaCommandService;
  private final EvaluationCriteriaQueryService evaluationCriteriaQueryService;

  EvaluationCriteriaCommandController(
      DefineEvaluationCriteriaCommandService defineEvaluationCriteriaCommandService,
      UpdateEvaluationCriteriaCommandService updateEvaluationCriteriaCommandService,
      EvaluationCriteriaQueryService evaluationCriteriaQueryService) {
    this.defineEvaluationCriteriaCommandService = defineEvaluationCriteriaCommandService;
    this.updateEvaluationCriteriaCommandService = updateEvaluationCriteriaCommandService;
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
    return ResponseEntity.status(HttpStatus.CREATED).body(responseOf(id));
  }

  /**
   * プロダクトの評価基準の評価項目と重みを更新し、200 で更新後の評価基準を返す（UC-PR-002）。定義と同じプロダクトの下のパスにする。
   * 同時の更新はサーバー側の version で検出するため、本文に version は持たない。
   */
  @PutMapping("/api/v1/products/{productId}/evaluation-criteria")
  public ResponseEntity<EvaluationCriteriaResponse> updateEvaluationCriteria(
      @PathVariable String productId,
      @Valid @RequestBody UpdateEvaluationCriteriaRequest request) {
    SnowflakeId id =
        updateEvaluationCriteriaCommandService.execute(request.toCommand(RequestIds.of(productId)));
    return ResponseEntity.ok(responseOf(id));
  }

  /** 保存した評価基準を ID で読み直し、応答に変換する。 */
  private EvaluationCriteriaResponse responseOf(SnowflakeId id) {
    EvaluationCriteria criteria = evaluationCriteriaQueryService.findById(id).orElseThrow();
    return EvaluationCriteriaResponse.from(criteria);
  }
}
