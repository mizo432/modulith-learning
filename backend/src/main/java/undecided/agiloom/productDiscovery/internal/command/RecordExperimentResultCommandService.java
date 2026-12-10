package undecided.agiloom.productDiscovery.internal.command;

import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkRequiredText;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.ExperimentPlanRepository;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.agiloom.productDiscovery.spi.ExperimentResultRecorded;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験結果記録コマンドサービス（UC-DIS-026）。 */
@Service
@Transactional
public class RecordExperimentResultCommandService {

  private final ExperimentPlanRepository experimentPlanRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RecordExperimentResultCommandService(
      ExperimentPlanRepository experimentPlanRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.experimentPlanRepository = experimentPlanRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull RecordExperimentResultCommand command) {
    if (command.getExperimentPlanId() == null) {
      throw new IllegalArgumentException("ExperimentPlan id must not be null");
    }
    // 実施結果は必須（UC-DIS-026 制約 1）。長さは項目辞書 2.6 の TEXT（無制限）に従い上限を設けない
    String result = checkRequiredText(command.getResult(), "ExperimentPlan result");
    String learning = blankToNull(command.getLearning());

    ExperimentPlan experimentPlan =
        experimentPlanRepository
            .findById(command.getExperimentPlanId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "ExperimentPlan not found: " + command.getExperimentPlanId()));

    LocalDateTime now = LocalDateTime.now(clock);
    experimentPlan.recordResult(result, learning, now);
    ExperimentPlan saved = experimentPlanRepository.save(experimentPlan);
    eventPublisher.publishEvent(
        new ExperimentResultRecorded(
            saved.getId(), saved.getHypothesisId(), result, learning, now));
    return saved.getId();
  }
}
