package undecided.agiloom.productDiscovery.internal.command;

import static undecided.agiloom.productDiscovery.internal.command.IssueInputs.blankToNull;
import static undecided.agiloom.productDiscovery.internal.command.IssueInputs.checkTitle;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.agiloom.productDiscovery.spi.IssueUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題更新コマンドサービス（UC-DIS-008）。 */
@Service
@Transactional
public class UpdateIssueCommandService {

  private final IssueRepository issueRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateIssueCommandService(
      IssueRepository issueRepository, ApplicationEventPublisher eventPublisher, Clock clock) {
    this.issueRepository = issueRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull UpdateIssueCommand command) {
    // ローカル変数に受けて null を弾き、NullAway に非 null を伝える
    String title = command.getTitle();
    if (title == null) {
      throw new IllegalArgumentException("Issue title must not be null");
    }
    checkTitle(title);
    IssueStatus status = command.getStatus();
    if (status == null) {
      throw new IllegalArgumentException("Issue status must not be null");
    }

    Issue issue =
        issueRepository
            .findById(command.getIssueId())
            .orElseThrow(
                () -> new EntityNotFoundException("Issue not found: " + command.getIssueId()));

    LocalDateTime now = LocalDateTime.now(clock);
    issue.update(
        title,
        blankToNull(command.getBackground()),
        blankToNull(command.getImpact()),
        status,
        now);
    Issue saved = issueRepository.save(issue);
    eventPublisher.publishEvent(
        new IssueUpdated(
            saved.getId(),
            saved.getTitle(),
            saved.getBackground(),
            saved.getImpact(),
            saved.getReporter(),
            saved.getStatus(),
            now));
    return saved.getId();
  }
}
