package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreatePersonaCommand;
import undecided.agiloom.productDiscovery.internal.command.CreatePersonaCommandService;
import undecided.agiloom.productDiscovery.internal.query.PersonaQueryService;
import undecided.agiloom.productDiscovery.spi.Persona;
import undecided.supporting.snowflake.SnowflakeId;

/** ペルソナのコマンド系API（UC-DIS-017）。 */
@RestController
@RequestMapping("/api/v1/personas")
public class PersonaCommandController {

  private final CreatePersonaCommandService createPersonaCommandService;
  private final PersonaQueryService personaQueryService;
  private final PersonaResponseConverter personaResponseConverter;

  public PersonaCommandController(
      CreatePersonaCommandService createPersonaCommandService,
      PersonaQueryService personaQueryService,
      PersonaResponseConverter personaResponseConverter) {
    this.createPersonaCommandService = createPersonaCommandService;
    this.personaQueryService = personaQueryService;
    this.personaResponseConverter = personaResponseConverter;
  }

  @PostMapping
  public ResponseEntity<PersonaResponse> createPersona(
      @Valid @RequestBody CreatePersonaRequest request) {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder()
            .name(request.getName())
            .userProfile(request.getUserProfile())
            .needs(request.getNeeds())
            .usageContext(request.getUsageContext())
            .assumptions(request.getAssumptions())
            .rationale(request.getRationale())
            .build();

    SnowflakeId id = createPersonaCommandService.execute(command);
    Persona persona = personaQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(personaResponseConverter.toPersonaResponse(persona));
  }
}
