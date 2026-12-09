package undecided.agiloom.productDiscovery.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.SuccessMetricRepository;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.agiloom.productDiscovery.spi.SuccessMetricUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標更新コマンドサービス（UC-DIS-021）。 */
@Service
@Transactional
public class UpdateSuccessMetricCommandService {

  private final SuccessMetricRepository successMetricRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateSuccessMetricCommandService(
      SuccessMetricRepository successMetricRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.successMetricRepository = successMetricRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull UpdateSuccessMetricCommand command) {
    // 指標名・定義は UC-DIS-021 の制約 1 で必須。桁数・数値の桁・コード形式は登録時（UC-DIS-020）と同じ
    String name = SuccessMetricInputs.checkName(command.getName());
    String definition = SuccessMetricInputs.checkDefinition(command.getDefinition());
    @Nullable String unit = SuccessMetricInputs.normalizeUnit(command.getUnit());
    @Nullable BigDecimal baseline =
        SuccessMetricInputs.checkMetricValue(command.getBaseline(), "SuccessMetric baseline");
    @Nullable BigDecimal targetValue =
        SuccessMetricInputs.checkMetricValue(command.getTargetValue(), "SuccessMetric targetValue");
    @Nullable String dataSource = SuccessMetricInputs.normalizeDataSource(command.getDataSource());
    @Nullable String updateFrequency =
        SuccessMetricInputs.normalizeUpdateFrequency(command.getUpdateFrequency());

    SuccessMetric successMetric =
        successMetricRepository
            .findById(command.getSuccessMetricId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "SuccessMetric not found: " + command.getSuccessMetricId()));

    LocalDateTime now = LocalDateTime.now(clock);
    successMetric.update(
        name, definition, unit, baseline, targetValue, dataSource, updateFrequency, now);
    SuccessMetric saved = successMetricRepository.save(successMetric);
    eventPublisher.publishEvent(
        new SuccessMetricUpdated(
            saved.getId(),
            saved.getProductGoalId(),
            saved.getName(),
            saved.getDefinition(),
            saved.getUnit(),
            saved.getBaseline(),
            saved.getTargetValue(),
            saved.getDataSource(),
            saved.getUpdateFrequency(),
            now));
    return saved.getId();
  }
}
