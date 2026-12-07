package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.ProductVisionRepository;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.agiloom.productDiscovery.spi.ProductVisionUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Vision更新コマンドサービス（UC-DIS-002）。 */
@Service
@Transactional
public class UpdateProductVisionCommandService {

  private final ProductVisionRepository productVisionRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateProductVisionCommandService(
      ProductVisionRepository productVisionRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.productVisionRepository = productVisionRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull UpdateProductVisionCommand command) {
    checkNonEmpty(
        command.getTargetUsers(),
        () -> new IllegalArgumentException("Product Vision targetUsers must not be empty"));
    checkMaxLength(
        command.getTargetUsers(), ProductVision.TARGET_USERS_MAX_LENGTH, "Product Vision targetUsers");
    checkNonEmpty(
        command.getProblem(),
        () -> new IllegalArgumentException("Product Vision problem must not be empty"));
    checkMaxLength(command.getProblem(), ProductVision.PROBLEM_MAX_LENGTH, "Product Vision problem");
    checkNonEmpty(
        command.getFutureVision(),
        () -> new IllegalArgumentException("Product Vision futureVision must not be empty"));
    checkMaxLength(
        command.getFutureVision(),
        ProductVision.FUTURE_VISION_MAX_LENGTH,
        "Product Vision futureVision");

    ProductVision productVision =
        productVisionRepository
            .findById(command.getProductVisionId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Product Vision not found: " + command.getProductVisionId()));

    LocalDateTime now = LocalDateTime.now(clock);
    productVision.update(command.getTargetUsers(), command.getProblem(), command.getFutureVision(), now);
    ProductVision saved = productVisionRepository.save(productVision);
    eventPublisher.publishEvent(
        new ProductVisionUpdated(
            saved.getId(), saved.getTargetUsers(), saved.getProblem(), saved.getFutureVision(), now));
    return saved.getId();
  }

  private static void checkMaxLength(String value, int maxLength, String fieldName) {
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          fieldName + " must be at most " + maxLength + " characters");
    }
  }
}
