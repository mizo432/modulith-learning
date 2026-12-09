package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.query.KanoEvaluationQueryService;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価結果の参照系API（UC-DIS-024）。 */
@RestController
@RequestMapping("/api/v1/kano-evaluations")
public class KanoEvaluationQueryController {

  private final KanoEvaluationQueryService kanoEvaluationQueryService;
  private final KanoEvaluationResponseConverter kanoEvaluationResponseConverter;

  public KanoEvaluationQueryController(
      KanoEvaluationQueryService kanoEvaluationQueryService,
      KanoEvaluationResponseConverter kanoEvaluationResponseConverter) {
    this.kanoEvaluationQueryService = kanoEvaluationQueryService;
    this.kanoEvaluationResponseConverter = kanoEvaluationResponseConverter;
  }

  /** Kano評価結果の一覧を新着順で取得する。条件は任意で、未指定の条件では絞り込まない。 */
  @GetMapping
  @Transactional(readOnly = true)
  public List<KanoEvaluationResponse> getKanoEvaluations(
      @RequestParam(required = false) String requestId,
      @RequestParam(required = false) KanoClassification classification) {
    SnowflakeId request = requestId == null ? null : SnowflakeId.of(Long.parseLong(requestId));
    return kanoEvaluationQueryService.search(request, classification).stream()
        .map(kanoEvaluationResponseConverter::toKanoEvaluationResponse)
        .toList();
  }

  /** IDを指定して Kano評価結果（Kano分類結果）の詳細を取得する。 */
  @GetMapping("/{id}")
  @Transactional(readOnly = true)
  public KanoEvaluationResponse getKanoEvaluation(@PathVariable String id) {
    KanoEvaluation kanoEvaluation =
        kanoEvaluationQueryService
            .findById(SnowflakeId.of(Long.parseLong(id)))
            .orElseThrow(() -> new EntityNotFoundException("KanoEvaluation not found: " + id));
    return kanoEvaluationResponseConverter.toKanoEvaluationResponse(kanoEvaluation);
  }
}
