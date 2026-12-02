package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.PersonaRepository;
import undecided.agiloom.productDiscovery.spi.Persona;
import undecided.agiloom.productDiscovery.spi.PersonaCreated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** ペルソナ作成コマンドサービス（UC-DIS-017）。 */
@Service
@Transactional
public class CreatePersonaCommandService {

  private final PersonaRepository personaRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public CreatePersonaCommandService(
      PersonaRepository personaRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.personaRepository = personaRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull CreatePersonaCommand command) {
    checkNonEmpty(
        command.getName(), () -> new IllegalArgumentException("Persona name must not be empty"));
    checkMaxLength(command.getName(), Persona.NAME_MAX_LENGTH, "Persona name");
    checkNonEmpty(
        command.getUserProfile(),
        () -> new IllegalArgumentException("Persona userProfile must not be empty"));
    checkMaxLength(command.getUserProfile(), Persona.USER_PROFILE_MAX_LENGTH, "Persona userProfile");
    checkMaxLength(command.getNeeds(), Persona.NEEDS_MAX_LENGTH, "Persona needs");
    checkMaxLength(command.getUsageContext(), Persona.USAGE_CONTEXT_MAX_LENGTH, "Persona usageContext");
    checkMaxLength(command.getAssumptions(), Persona.ASSUMPTIONS_MAX_LENGTH, "Persona assumptions");
    checkMaxLength(command.getRationale(), Persona.RATIONALE_MAX_LENGTH, "Persona rationale");

    LocalDateTime now = LocalDateTime.now(clock);
    Persona persona =
        Persona.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .name(command.getName())
            .userProfile(command.getUserProfile())
            .needs(command.getNeeds())
            .usageContext(command.getUsageContext())
            .assumptions(command.getAssumptions())
            .rationale(command.getRationale())
            .createdAt(now)
            .updatedAt(now)
            .build();

    Persona saved = personaRepository.save(persona);
    eventPublisher.publishEvent(new PersonaCreated(saved.getId(), saved.getName(), now));
    return saved.getId();
  }

  private static void checkMaxLength(@Nullable String value, int maxLength, String fieldName) {
    if (value != null && value.length() > maxLength) {
      throw new IllegalArgumentException(
          fieldName + " must be at most " + maxLength + " characters");
    }
  }
}
