package undecided.agiloom.productDiscovery.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.KanoEvaluationRepository;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoEvaluationCompleted;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価実施コマンドサービス（UC-DIS-023）。 */
@Service
@Transactional
public class ConductKanoEvaluationCommandService {

  private final KanoEvaluationRepository kanoEvaluationRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public ConductKanoEvaluationCommandService(
      KanoEvaluationRepository kanoEvaluationRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.kanoEvaluationRepository = kanoEvaluationRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull ConductKanoEvaluationCommand command) {
    if (command.getKanoEvaluationId() == null) {
      throw new IllegalArgumentException("KanoEvaluation kanoEvaluationId must not be null");
    }
    // 回答は必須（UC-DIS-023 制約 1）
    if (command.getResponses() == null || command.getResponses().isEmpty()) {
      throw new IllegalArgumentException("KanoEvaluation responses must not be empty");
    }
    // 前置条件：Kano質問票が既に存在すること
    KanoEvaluation kanoEvaluation =
        kanoEvaluationRepository
            .findById(command.getKanoEvaluationId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "KanoEvaluation not found: " + command.getKanoEvaluationId()));

    LocalDateTime now = LocalDateTime.now(clock);
    KanoClassification classification = kanoEvaluation.evaluate(command.getResponses(), now);
    KanoEvaluation saved = kanoEvaluationRepository.save(kanoEvaluation);
    eventPublisher.publishEvent(
        new KanoEvaluationCompleted(
            saved.getId(),
            saved.getRequestId(),
            command.getResponses().size(),
            classification,
            now));
    return saved.getId();
  }
}
