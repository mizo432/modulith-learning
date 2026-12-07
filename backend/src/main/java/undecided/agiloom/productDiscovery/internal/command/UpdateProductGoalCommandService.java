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
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goal更新コマンドサービス（UC-DIS-005）。 */
@Service
@Transactional
public class UpdateProductGoalCommandService {

  private final ProductGoalRepository productGoalRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateProductGoalCommandService(
      ProductGoalRepository productGoalRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.productGoalRepository = productGoalRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull UpdateProductGoalCommand command) {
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
    if (command.getStatus() == null) {
      throw new IllegalArgumentException("Product Goal status must not be null");
    }

    ProductGoal productGoal =
        productGoalRepository
            .findById(command.getProductGoalId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Product Goal not found: " + command.getProductGoalId()));

    LocalDateTime now = LocalDateTime.now(clock);
    productGoal.update(
        command.getTitle(),
        command.getDescription(),
        command.getStartDate(),
        command.getEndDate(),
        command.getStatus(),
        now);
    ProductGoal saved = productGoalRepository.save(productGoal);
    eventPublisher.publishEvent(
        new ProductGoalUpdated(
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
