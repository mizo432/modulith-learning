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
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanCreated;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** 実験計画作成コマンドサービス（UC-DIS-025）。 */
@Service
@Transactional
public class CreateExperimentPlanCommandService {

  private final ExperimentPlanRepository experimentPlanRepository;
  private final HypothesisRepository hypothesisRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public CreateExperimentPlanCommandService(
      ExperimentPlanRepository experimentPlanRepository,
      HypothesisRepository hypothesisRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.experimentPlanRepository = experimentPlanRepository;
    this.hypothesisRepository = hypothesisRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull CreateExperimentPlanCommand command) {
    if (command.getHypothesisId() == null) {
      throw new IllegalArgumentException("ExperimentPlan hypothesisId must not be null");
    }
    String title =
        checkRequiredText(
            command.getTitle(), ExperimentPlan.TITLE_MAX_LENGTH, "ExperimentPlan title");
    // 計画内容は TEXT（項目辞書 2.6 で長さ無制限）。目的を記述するため必須（UC-DIS-025 制約 1）
    String planContent = blankToNull(command.getPlanContent());
    if (planContent == null) {
      throw new IllegalArgumentException("ExperimentPlan planContent must not be blank");
    }
    // 前置条件: 関連仮説が既に存在すること
    if (!hypothesisRepository.existsById(command.getHypothesisId())) {
      throw new EntityNotFoundException("Hypothesis not found: " + command.getHypothesisId());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    ExperimentPlan experimentPlan =
        ExperimentPlan.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .hypothesisId(command.getHypothesisId())
            .title(title)
            .planContent(planContent)
            // 作成時の状態は DRAFT（項目辞書 2.6 の初期値）。結果・学びは UC-DIS-026 で記録する
            .status(ExperimentPlanStatus.DRAFT)
            .createdAt(now)
            .updatedAt(now)
            .build();

    ExperimentPlan saved = experimentPlanRepository.save(experimentPlan);
    eventPublisher.publishEvent(
        new ExperimentPlanCreated(
            saved.getId(), saved.getHypothesisId(), saved.getTitle(), saved.getPlanContent(), now));
    return saved.getId();
  }
}
