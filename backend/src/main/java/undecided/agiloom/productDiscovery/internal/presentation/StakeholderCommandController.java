package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.RegisterStakeholderCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterStakeholderCommandService;
import undecided.agiloom.productDiscovery.internal.query.StakeholderQueryService;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

/** ステークホルダーのコマンド系API（UC-DIS-014）。 */
@RestController
@RequestMapping("/api/v1/stakeholders")
public class StakeholderCommandController {

  private final RegisterStakeholderCommandService registerStakeholderCommandService;
  private final StakeholderQueryService stakeholderQueryService;
  private final StakeholderResponseConverter stakeholderResponseConverter;

  public StakeholderCommandController(
      RegisterStakeholderCommandService registerStakeholderCommandService,
      StakeholderQueryService stakeholderQueryService,
      StakeholderResponseConverter stakeholderResponseConverter) {
    this.registerStakeholderCommandService = registerStakeholderCommandService;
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
}
