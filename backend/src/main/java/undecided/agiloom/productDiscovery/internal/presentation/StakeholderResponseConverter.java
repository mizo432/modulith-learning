package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.Stakeholder;

/** StakeholderエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class StakeholderResponseConverter {

  public StakeholderResponse toStakeholderResponse(Stakeholder stakeholder) {
    return StakeholderResponse.builder()
        .id(stakeholder.getId())
        .name(stakeholder.getName())
        .organization(stakeholder.getOrganization())
        .interest(stakeholder.getInterest())
        .impactScope(stakeholder.getImpactScope())
        .contactMethod(stakeholder.getContactMethod())
        .registeredAt(stakeholder.getRegisteredAt())
        .updatedAt(stakeholder.getUpdatedAt())
        .build();
  }
}
