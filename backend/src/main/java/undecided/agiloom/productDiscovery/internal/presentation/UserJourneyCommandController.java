package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreateUserJourneyCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateUserJourneyCommandService;
import undecided.agiloom.productDiscovery.internal.query.UserJourneyQueryService;
import undecided.agiloom.productDiscovery.spi.UserJourney;
import undecided.supporting.snowflake.SnowflakeId;

/** ユーザージャーニーのコマンド系API（UC-DIS-019）。 */
@RestController
@RequestMapping("/api/v1/user-journeys")
public class UserJourneyCommandController {

  private final CreateUserJourneyCommandService createUserJourneyCommandService;
  private final UserJourneyQueryService userJourneyQueryService;
  private final UserJourneyResponseConverter userJourneyResponseConverter;

  public UserJourneyCommandController(
      CreateUserJourneyCommandService createUserJourneyCommandService,
      UserJourneyQueryService userJourneyQueryService,
      UserJourneyResponseConverter userJourneyResponseConverter) {
    this.createUserJourneyCommandService = createUserJourneyCommandService;
    this.userJourneyQueryService = userJourneyQueryService;
    this.userJourneyResponseConverter = userJourneyResponseConverter;
  }

  @PostMapping
  public ResponseEntity<UserJourneyResponse> createUserJourney(
      @Valid @RequestBody CreateUserJourneyRequest request) {
    CreateUserJourneyCommand command =
        CreateUserJourneyCommand.builder()
            .personaId(request.getPersonaId())
            .title(request.getTitle())
            .scene(request.getScene())
            .action(request.getAction())
            .problem(request.getProblem())
            .emotion(request.getEmotion())
            .opportunity(request.getOpportunity())
            .build();

    SnowflakeId id = createUserJourneyCommandService.execute(command);
    UserJourney created = userJourneyQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(userJourneyResponseConverter.toUserJourneyResponse(created));
  }
}
