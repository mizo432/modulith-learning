package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.UserJourney;

/** UserJourneyエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class UserJourneyResponseConverter {

  public UserJourneyResponse toUserJourneyResponse(UserJourney userJourney) {
    return UserJourneyResponse.builder()
        .id(userJourney.getId())
        .personaId(userJourney.getPersonaId())
        .title(userJourney.getTitle())
        .scene(userJourney.getScene())
        .action(userJourney.getAction())
        .problem(userJourney.getProblem())
        .emotion(userJourney.getEmotion())
        .opportunity(userJourney.getOpportunity())
        .createdAt(userJourney.getCreatedAt())
        .updatedAt(userJourney.getUpdatedAt())
        .build();
  }
}
