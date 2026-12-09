package undecided.agiloom.productDiscovery.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.StakeholderRepository;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.agiloom.productDiscovery.spi.StakeholderUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/** ステークホルダー更新コマンドサービス（UC-DIS-015）。 */
@Service
@Transactional
public class UpdateStakeholderCommandService {

  private final StakeholderRepository stakeholderRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateStakeholderCommandService(
      StakeholderRepository stakeholderRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.stakeholderRepository = stakeholderRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull UpdateStakeholderCommand command) {
    // 名前・連絡方法は UC-DIS-015 の制約 1 で必須。桁数・コード形式は登録時（UC-DIS-014）と同じ
    String name = StakeholderInputs.checkName(command.getName());
    String contactMethod = StakeholderInputs.checkContactMethod(command.getContactMethod());
    String organization = StakeholderInputs.normalizeOrganization(command.getOrganization());
    String interest = StakeholderInputs.normalizeInterest(command.getInterest());
    String impactScope = StakeholderInputs.normalizeImpactScope(command.getImpactScope());

    Stakeholder stakeholder =
        stakeholderRepository
            .findById(command.getStakeholderId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Stakeholder not found: " + command.getStakeholderId()));

    LocalDateTime now = LocalDateTime.now(clock);
    stakeholder.update(name, organization, interest, impactScope, contactMethod, now);
    Stakeholder saved = stakeholderRepository.save(stakeholder);
    eventPublisher.publishEvent(
        new StakeholderUpdated(
            saved.getId(),
            saved.getName(),
            saved.getOrganization(),
            saved.getInterest(),
            saved.getImpactScope(),
            saved.getContactMethod(),
            now));
    return saved.getId();
  }
}
