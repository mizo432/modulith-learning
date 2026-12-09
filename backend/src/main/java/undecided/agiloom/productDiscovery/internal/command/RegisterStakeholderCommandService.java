package undecided.agiloom.productDiscovery.internal.command;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.StakeholderRepository;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.agiloom.productDiscovery.spi.StakeholderRegistered;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** ステークホルダー登録コマンドサービス（UC-DIS-014）。 */
@Service
@Transactional
public class RegisterStakeholderCommandService {

  private final StakeholderRepository stakeholderRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RegisterStakeholderCommandService(
      StakeholderRepository stakeholderRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.stakeholderRepository = stakeholderRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull RegisterStakeholderCommand command) {
    // 名前・連絡方法は UC-DIS-014 の制約 1 で必須
    String name = StakeholderInputs.checkName(command.getName());
    String contactMethod = StakeholderInputs.checkContactMethod(command.getContactMethod());
    String organization = StakeholderInputs.normalizeOrganization(command.getOrganization());
    String interest = StakeholderInputs.normalizeInterest(command.getInterest());
    String impactScope = StakeholderInputs.normalizeImpactScope(command.getImpactScope());

    LocalDateTime now = LocalDateTime.now(clock);
    Stakeholder stakeholder =
        Stakeholder.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .name(name)
            .organization(organization)
            .interest(interest)
            .impactScope(impactScope)
            .contactMethod(contactMethod)
            .registeredAt(now)
            .updatedAt(now)
            .build();

    Stakeholder saved = stakeholderRepository.save(stakeholder);
    eventPublisher.publishEvent(
        new StakeholderRegistered(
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
