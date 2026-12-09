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
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.internal.SuccessMetricRepository;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.agiloom.productDiscovery.spi.SuccessMetricRegistered;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** 成功指標登録コマンドサービス（UC-DIS-020）。 */
@Service
@Transactional
public class RegisterSuccessMetricCommandService {

  private final SuccessMetricRepository successMetricRepository;
  private final ProductGoalRepository productGoalRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RegisterSuccessMetricCommandService(
      SuccessMetricRepository successMetricRepository,
      ProductGoalRepository productGoalRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.successMetricRepository = successMetricRepository;
    this.productGoalRepository = productGoalRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull RegisterSuccessMetricCommand command) {
    if (command.getProductGoalId() == null) {
      throw new IllegalArgumentException("SuccessMetric productGoalId must not be null");
    }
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
    // 所属する Product Goal が既に存在すること（物理データモデルの product_goal_id）
    if (!productGoalRepository.existsById(command.getProductGoalId())) {
      throw new EntityNotFoundException("ProductGoal not found: " + command.getProductGoalId());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    SuccessMetric successMetric =
        SuccessMetric.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .productGoalId(command.getProductGoalId())
            .name(name)
            .definition(definition)
            .unit(unit)
            .baseline(baseline)
            .targetValue(targetValue)
            .dataSource(dataSource)
            .updateFrequency(updateFrequency)
            .createdAt(now)
            .updatedAt(now)
            .build();

    SuccessMetric saved = successMetricRepository.save(successMetric);
    eventPublisher.publishEvent(
        new SuccessMetricRegistered(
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
