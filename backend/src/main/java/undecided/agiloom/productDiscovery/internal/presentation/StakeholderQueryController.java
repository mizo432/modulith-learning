package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.query.StakeholderQueryService;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

/** ステークホルダーの参照系API（UC-DIS-016）。 */
@RestController
@RequestMapping("/api/v1/stakeholders")
public class StakeholderQueryController {

  private final StakeholderQueryService stakeholderQueryService;
  private final StakeholderResponseConverter stakeholderResponseConverter;

  public StakeholderQueryController(
      StakeholderQueryService stakeholderQueryService,
      StakeholderResponseConverter stakeholderResponseConverter) {
    this.stakeholderQueryService = stakeholderQueryService;
    this.stakeholderResponseConverter = stakeholderResponseConverter;
  }

  /** ステークホルダーの一覧を新着順で取得する。条件は任意で、未指定の条件では絞り込まない。 */
  @GetMapping
  @Transactional(readOnly = true)
  public List<StakeholderResponse> getStakeholders(
      @RequestParam(required = false) String impactScope,
      @RequestParam(required = false) String contactMethod) {
    return stakeholderQueryService.search(impactScope, contactMethod).stream()
        .map(stakeholderResponseConverter::toStakeholderResponse)
        .toList();
  }

  /** IDを指定してステークホルダーの詳細を取得する。 */
  @GetMapping("/{stakeholderId}")
  @Transactional(readOnly = true)
  public StakeholderResponse getStakeholder(@PathVariable String stakeholderId) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（HypothesisQueryController と同じ）
    Stakeholder stakeholder =
        stakeholderQueryService
            .findById(SnowflakeId.of(Long.parseLong(stakeholderId)))
            .orElseThrow(
                () -> new EntityNotFoundException("Stakeholder not found: " + stakeholderId));
    return stakeholderResponseConverter.toStakeholderResponse(stakeholder);
  }
}
