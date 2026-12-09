package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.RegisterStakeholderCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterStakeholderCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateStakeholderCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateStakeholderCommandService;
import undecided.agiloom.productDiscovery.internal.query.StakeholderQueryService;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

/** ステークホルダーのコマンド系API（UC-DIS-014 登録、UC-DIS-015 更新）。 */
@RestController
@RequestMapping("/api/v1/stakeholders")
public class StakeholderCommandController {

  private final RegisterStakeholderCommandService registerStakeholderCommandService;
  private final UpdateStakeholderCommandService updateStakeholderCommandService;
  private final StakeholderQueryService stakeholderQueryService;
  private final StakeholderResponseConverter stakeholderResponseConverter;

  public StakeholderCommandController(
      RegisterStakeholderCommandService registerStakeholderCommandService,
      UpdateStakeholderCommandService updateStakeholderCommandService,
      StakeholderQueryService stakeholderQueryService,
      StakeholderResponseConverter stakeholderResponseConverter) {
    this.registerStakeholderCommandService = registerStakeholderCommandService;
    this.updateStakeholderCommandService = updateStakeholderCommandService;
    this.stakeholderQueryService = stakeholderQueryService;
    this.stakeholderResponseConverter = stakeholderResponseConverter;
  }

  @PostMapping
  public ResponseEntity<StakeholderResponse> registerStakeholder(
      @Valid @RequestBody RegisterStakeholderRequest request) {
    RegisterStakeholderCommand command =
        RegisterStakeholderCommand.builder()
            .name(request.getName())
            .organization(request.getOrganization())
            .interest(request.getInterest())
            .impactScope(request.getImpactScope())
            .contactMethod(request.getContactMethod())
            .build();

    SnowflakeId id = registerStakeholderCommandService.execute(command);
    Stakeholder registered = stakeholderQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(stakeholderResponseConverter.toStakeholderResponse(registered));
  }

  @PutMapping("/{stakeholderId}")
  public ResponseEntity<StakeholderResponse> updateStakeholder(
      @PathVariable String stakeholderId, @Valid @RequestBody UpdateStakeholderRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（HypothesisCommandController と同じ）
    UpdateStakeholderCommand command =
        UpdateStakeholderCommand.builder()
            .stakeholderId(SnowflakeId.of(Long.parseLong(stakeholderId)))
            .name(request.getName())
            .organization(request.getOrganization())
            .interest(request.getInterest())
            .impactScope(request.getImpactScope())
            .contactMethod(request.getContactMethod())
            .build();

    SnowflakeId id = updateStakeholderCommandService.execute(command);
    Stakeholder updated = stakeholderQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(stakeholderResponseConverter.toStakeholderResponse(updated));
  }
}
