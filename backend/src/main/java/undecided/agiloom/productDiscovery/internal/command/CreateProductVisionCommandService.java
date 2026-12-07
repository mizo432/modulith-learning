package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.ProductVisionRepository;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.agiloom.productDiscovery.spi.ProductVisionCreated;
import undecided.agiloom.productDiscovery.spi.ProductVisionStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** Product Vision作成コマンドサービス（UC-DIS-001）。 */
@Service
@Transactional
public class CreateProductVisionCommandService {

  private final ProductVisionRepository productVisionRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public CreateProductVisionCommandService(
      ProductVisionRepository productVisionRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.productVisionRepository = productVisionRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull CreateProductVisionCommand command) {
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
    // UC-DIS-001の前置条件「プロダクトビジョンが未作成であること」
    if (productVisionRepository.count() > 0) {
      throw new IllegalStateException("Product Vision already exists");
    }

    LocalDateTime now = LocalDateTime.now(clock);
    ProductVision productVision =
        ProductVision.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .targetUsers(command.getTargetUsers())
            .problem(command.getProblem())
            .futureVision(command.getFutureVision())
            .status(ProductVisionStatus.PUBLISHED)
            .createdAt(now)
            .updatedAt(now)
            .build();

    ProductVision saved = productVisionRepository.save(productVision);
    eventPublisher.publishEvent(
        new ProductVisionCreated(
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
