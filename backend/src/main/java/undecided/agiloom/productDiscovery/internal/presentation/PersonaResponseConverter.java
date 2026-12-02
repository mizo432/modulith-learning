package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.Persona;

/** PersonaエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class PersonaResponseConverter {

  public PersonaResponse toPersonaResponse(Persona persona) {
    return PersonaResponse.builder()
        .id(persona.getId())
        .name(persona.getName())
        .userProfile(persona.getUserProfile())
        .needs(persona.getNeeds())
        .usageContext(persona.getUsageContext())
        .assumptions(persona.getAssumptions())
        .rationale(persona.getRationale())
        .createdAt(persona.getCreatedAt())
        .updatedAt(persona.getUpdatedAt())
        .build();
  }
}
