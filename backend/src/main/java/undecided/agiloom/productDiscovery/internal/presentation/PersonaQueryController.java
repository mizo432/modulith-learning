package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.query.PersonaQueryService;
import undecided.agiloom.productDiscovery.spi.Persona;
import undecided.supporting.snowflake.SnowflakeId;

/** ペルソナの参照系API。 */
@RestController
@RequestMapping("/api/v1/personas")
public class PersonaQueryController {

  private final PersonaQueryService personaQueryService;
  private final PersonaResponseConverter personaResponseConverter;

  public PersonaQueryController(
      PersonaQueryService personaQueryService,
      PersonaResponseConverter personaResponseConverter) {
    this.personaQueryService = personaQueryService;
    this.personaResponseConverter = personaResponseConverter;
  }

  @GetMapping
  @Transactional(readOnly = true)
  public List<PersonaResponse> getPersonas(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
    return personaQueryService.findAll(pageable).stream()
        .map(personaResponseConverter::toPersonaResponse)
        .toList();
  }

  @GetMapping("/{id}")
  @Transactional(readOnly = true)
  public PersonaResponse getPersona(@PathVariable @NotNull String id) {
    SnowflakeId snowflakeId = SnowflakeId.of(Long.parseLong(id));
    Persona persona =
        personaQueryService
            .findById(snowflakeId)
            .orElseThrow(() -> new IllegalArgumentException("Persona not found: " + id));
    return personaResponseConverter.toPersonaResponse(persona);
  }
}
