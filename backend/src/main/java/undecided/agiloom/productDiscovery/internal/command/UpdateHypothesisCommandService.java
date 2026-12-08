package undecided.agiloom.productDiscovery.internal.command;

import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.agiloom.productDiscovery.spi.HypothesisUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説更新コマンドサービス（UC-DIS-011）。 */
@Service
@Transactional
public class UpdateHypothesisCommandService {

  private final HypothesisRepository hypothesisRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateHypothesisCommandService(
      HypothesisRepository hypothesisRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.hypothesisRepository = hypothesisRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull UpdateHypothesisCommand command) {
    String title = HypothesisInputs.checkTitle(command.getTitle());
    String verificationMethod =
        HypothesisInputs.checkVerificationMethod(command.getVerificationMethod());
    HypothesisStatus status = command.getStatus();
    if (status == null) {
      throw new IllegalArgumentException("Hypothesis status must not be null");
    }

    Hypothesis hypothesis =
        hypothesisRepository
            .findById(command.getHypothesisId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Hypothesis not found: " + command.getHypothesisId()));

    LocalDateTime now = LocalDateTime.now(clock);
    hypothesis.update(
        title, blankToNull(command.getHypothesisContent()), verificationMethod, status, now);
    Hypothesis saved = hypothesisRepository.save(hypothesis);
    eventPublisher.publishEvent(
        new HypothesisUpdated(
            saved.getId(),
            saved.getIssueId(),
            saved.getTitle(),
            saved.getHypothesisContent(),
            saved.getVerificationMethod(),
            saved.getStatus(),
            now));
    return saved.getId();
  }
}
