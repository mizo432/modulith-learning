package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueRegistered;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** 課題登録コマンドサービス（UC-DIS-007）。 */
@Service
@Transactional
public class RegisterIssueCommandService {

  private final IssueRepository issueRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RegisterIssueCommandService(
      IssueRepository issueRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.issueRepository = issueRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull RegisterIssueCommand command) {
    // checkNonEmpty は null を素通しするため、必須項目の null は先に弾く
    if (command.getTitle() == null) {
      throw new IllegalArgumentException("Issue title must not be null");
    }
    checkNonEmpty(
        command.getTitle(), () -> new IllegalArgumentException("Issue title must not be empty"));
    checkMaxLength(command.getTitle(), Issue.TITLE_MAX_LENGTH, "Issue title");
    String reporter = blankToNull(command.getReporter());
    if (reporter != null) {
      checkMaxLength(reporter, Issue.REPORTER_MAX_LENGTH, "Issue reporter");
    }

    LocalDateTime now = LocalDateTime.now(clock);
    Issue issue =
        Issue.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .title(command.getTitle())
            .background(blankToNull(command.getBackground()))
            .impact(blankToNull(command.getImpact()))
            .reporter(reporter)
            // 登録時の状態は NEW（項目辞書 2.4 の初期値、INF-DIS-03）
            .status(IssueStatus.NEW)
            .createdAt(now)
            .updatedAt(now)
            .build();

    Issue saved = issueRepository.save(issue);
    eventPublisher.publishEvent(
        new IssueRegistered(
            saved.getId(),
            saved.getTitle(),
            saved.getBackground(),
            saved.getImpact(),
            saved.getReporter(),
            now));
    return saved.getId();
  }

  private static @Nullable String blankToNull(@Nullable String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private static void checkMaxLength(String value, int maxLength, String fieldName) {
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          fieldName + " must be at most " + maxLength + " characters");
    }
  }
}
