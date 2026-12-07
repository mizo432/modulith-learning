package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.internal.ProductVisionRepository;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalCreated;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** Product Goal作成コマンドサービス（UC-DIS-004）。 */
@Service
@Transactional
public class CreateProductGoalCommandService {

  private final ProductGoalRepository productGoalRepository;
  private final ProductVisionRepository productVisionRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public CreateProductGoalCommandService(
      ProductGoalRepository productGoalRepository,
      ProductVisionRepository productVisionRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.productGoalRepository = productGoalRepository;
    this.productVisionRepository = productVisionRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull CreateProductGoalCommand command) {
    if (command.getProductVisionId() == null) {
      throw new IllegalArgumentException("Product Goal productVisionId must not be null");
    }
    checkNonEmpty(
        command.getTitle(),
        () -> new IllegalArgumentException("Product Goal title must not be empty"));
    checkMaxLength(command.getTitle(), ProductGoal.TITLE_MAX_LENGTH, "Product Goal title");
    checkNonEmpty(
        command.getDescription(),
        () -> new IllegalArgumentException("Product Goal description must not be empty"));
    checkMaxLength(
        command.getDescription(), ProductGoal.DESCRIPTION_MAX_LENGTH, "Product Goal description");
    if (command.getStartDate() == null || command.getEndDate() == null) {
      throw new IllegalArgumentException("Product Goal startDate and endDate must not be null");
    }
    if (command.getEndDate().isBefore(command.getStartDate())) {
      throw new IllegalArgumentException("Product Goal endDate must not be before startDate");
    }
    if (!productVisionRepository.existsById(command.getProductVisionId())) {
      throw new EntityNotFoundException(
          "Product Vision not found: " + command.getProductVisionId());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    // 状態遷移図では UC-DIS-004 で 未設定 → 進行中 に遷移するため、作成時は進行中で登録する
    ProductGoal productGoal =
        ProductGoal.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .productVisionId(command.getProductVisionId())
            .title(command.getTitle())
            .description(command.getDescription())
            .startDate(command.getStartDate())
            .endDate(command.getEndDate())
            .status(ProductGoalStatus.IN_PROGRESS)
            .createdAt(now)
            .updatedAt(now)
            .build();

    ProductGoal saved = productGoalRepository.save(productGoal);
    eventPublisher.publishEvent(
        new ProductGoalCreated(
            saved.getId(),
            saved.getProductVisionId(),
            saved.getTitle(),
            saved.getDescription(),
            saved.getStartDate(),
            saved.getEndDate(),
            saved.getStatus(),
            now));
    return saved.getId();
  }

  private static void checkMaxLength(String value, int maxLength, String fieldName) {
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          fieldName + " must be at most " + maxLength + " characters");
    }
  }
}
