package undecided.agiloom.productDiscovery.internal.command;

import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkMaxLength;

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
    String name = blankToNull(command.getName());
    if (name == null) {
      throw new IllegalArgumentException("Stakeholder name must not be blank");
    }
    checkMaxLength(name, Stakeholder.NAME_MAX_LENGTH, "Stakeholder name");
    String contactMethod = blankToNull(command.getContactMethod());
    if (contactMethod == null) {
      throw new IllegalArgumentException("Stakeholder contactMethod must not be blank");
    }
    checkCategoryCode(contactMethod, "Stakeholder contactMethod");
    String organization = blankToNull(command.getOrganization());
    if (organization != null) {
      checkMaxLength(organization, Stakeholder.ORGANIZATION_MAX_LENGTH, "Stakeholder organization");
    }
    String interest = blankToNull(command.getInterest());
    if (interest != null) {
      checkMaxLength(interest, Stakeholder.INTEREST_MAX_LENGTH, "Stakeholder interest");
    }
    String impactScope = blankToNull(command.getImpactScope());
    if (impactScope != null) {
      checkCategoryCode(impactScope, "Stakeholder impactScope");
    }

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

  /** カテゴリーコード（項目辞書 CS-CODE、最大 50 文字）であることを検証します。値集合の存在チェックは行いません。 */
  private static void checkCategoryCode(String value, String fieldName) {
    checkMaxLength(value, Stakeholder.CATEGORY_CODE_MAX_LENGTH, fieldName);
    if (!Stakeholder.CATEGORY_CODE_PATTERN.matcher(value).matches()) {
      throw new IllegalArgumentException(
          fieldName + " must consist of uppercase letters and underscores");
    }
  }
}
