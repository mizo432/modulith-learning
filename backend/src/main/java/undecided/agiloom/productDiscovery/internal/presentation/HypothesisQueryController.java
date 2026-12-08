package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.query.HypothesisQueryService;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説の参照系API（UC-DIS-012）。 */
@RestController
@RequestMapping("/api/v1/hypotheses")
public class HypothesisQueryController {

  private final HypothesisQueryService hypothesisQueryService;
  private final HypothesisResponseConverter hypothesisResponseConverter;

  public HypothesisQueryController(
      HypothesisQueryService hypothesisQueryService,
      HypothesisResponseConverter hypothesisResponseConverter) {
    this.hypothesisQueryService = hypothesisQueryService;
    this.hypothesisResponseConverter = hypothesisResponseConverter;
  }

  /** 仮説の一覧を新着順で取得する。条件は任意で、未指定の条件では絞り込まない。 */
  @GetMapping
  @Transactional(readOnly = true)
  public List<HypothesisResponse> getHypotheses(
      @RequestParam(required = false) String issueId,
      @RequestParam(required = false) HypothesisStatus status) {
    SnowflakeId issue = issueId == null ? null : SnowflakeId.of(Long.parseLong(issueId));
    return hypothesisQueryService.search(issue, status).stream()
        .map(hypothesisResponseConverter::toHypothesisResponse)
        .toList();
  }

  /** IDを指定して仮説の詳細を取得する。 */
  @GetMapping("/{id}")
  @Transactional(readOnly = true)
  public HypothesisResponse getHypothesis(@PathVariable String id) {
    Hypothesis hypothesis =
        hypothesisQueryService
            .findById(SnowflakeId.of(Long.parseLong(id)))
            .orElseThrow(() -> new EntityNotFoundException("Hypothesis not found: " + id));
    return hypothesisResponseConverter.toHypothesisResponse(hypothesis);
  }
}
