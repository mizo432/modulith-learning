package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkMaxLength;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkRequiredText;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.normalizeOptionalText;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.PersonaRepository;
import undecided.agiloom.productDiscovery.internal.UserJourneyRepository;
import undecided.agiloom.productDiscovery.spi.UserJourney;
import undecided.agiloom.productDiscovery.spi.UserJourneyCreated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** ユーザージャーニー作成コマンドサービス（UC-DIS-019）。 */
@Service
@Transactional
public class CreateUserJourneyCommandService {

  private final UserJourneyRepository userJourneyRepository;
  private final PersonaRepository personaRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public CreateUserJourneyCommandService(
      UserJourneyRepository userJourneyRepository,
      PersonaRepository personaRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.userJourneyRepository = userJourneyRepository;
    this.personaRepository = personaRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull CreateUserJourneyCommand command) {
    if (command.getPersonaId() == null) {
      throw new IllegalArgumentException("UserJourney personaId must not be null");
    }
    // checkNonEmpty は null を素通しするため、必須項目の null は先に弾く
    if (command.getTitle() == null) {
      throw new IllegalArgumentException("UserJourney title must not be null");
    }
    checkNonEmpty(
        command.getTitle(),
        () -> new IllegalArgumentException("UserJourney title must not be empty"));
    checkMaxLength(command.getTitle(), UserJourney.TITLE_MAX_LENGTH, "UserJourney title");
    String scene =
        normalizeOptionalText(command.getScene(), UserJourney.SCENE_MAX_LENGTH, "UserJourney scene");
    // 行動・課題は UC-DIS-019 の制約 1 で必須、制約 2 で 1000 文字以内
    String action =
        checkRequiredText(command.getAction(), UserJourney.ACTION_MAX_LENGTH, "UserJourney action");
    String problem =
        checkRequiredText(
            command.getProblem(), UserJourney.PROBLEM_MAX_LENGTH, "UserJourney problem");
    String emotion =
        normalizeOptionalText(
            command.getEmotion(), UserJourney.EMOTION_MAX_LENGTH, "UserJourney emotion");
    String opportunity =
        normalizeOptionalText(
            command.getOpportunity(),
            UserJourney.OPPORTUNITY_MAX_LENGTH,
            "UserJourney opportunity");
    // ユーザージャーニーはペルソナに属する（物理データモデル user_journey.persona_id NOT NULL）
    if (!personaRepository.existsById(command.getPersonaId())) {
      throw new EntityNotFoundException("Persona not found: " + command.getPersonaId());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    UserJourney userJourney =
        UserJourney.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .personaId(command.getPersonaId())
            .title(command.getTitle())
            .scene(scene)
            .action(action)
            .problem(problem)
            .emotion(emotion)
            .opportunity(opportunity)
            .createdAt(now)
            .updatedAt(now)
            .build();

    UserJourney saved = userJourneyRepository.save(userJourney);
    eventPublisher.publishEvent(
        new UserJourneyCreated(
            saved.getId(),
            saved.getPersonaId(),
            saved.getTitle(),
            saved.getScene(),
            saved.getAction(),
            saved.getProblem(),
            saved.getEmotion(),
            saved.getOpportunity(),
            now));
    return saved.getId();
  }
}
