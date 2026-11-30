package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.IssueUpdated;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題更新サービス（UC-BL-002）。
 *
 * <p>課題名と詳細は必須で、詳細は2000文字以内です。更新はスクラムチームメンバーのみ可能です。
 * 状態は VAR-BL-06 の遷移ルールに従い、遷移できない組み合わせはエラーになります。
 * 更新後に EVT-BL-002「課題が更新された」を発行します。
 */
@Service
@Transactional
class UpdateRegisteredIssueCommandService {

  private final RegisteredIssueRepository registeredIssueRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateRegisteredIssueCommandService(
      @NonNull RegisteredIssueRepository registeredIssueRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.registeredIssueRepository = registeredIssueRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 課題を更新します。
   *
   * @param command 更新コマンド
   * @return 更新された課題のID
   */
  public SnowflakeId execute(@NonNull UpdateRegisteredIssueCommand command) {
    if (command.title().isBlank()) {
      throw new IllegalArgumentException("Registered issue title must not be empty");
    }
    if (command.title().length() > RegisteredIssue.TITLE_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Registered issue title must not exceed "
              + RegisteredIssue.TITLE_MAX_LENGTH
              + " characters");
    }
    if (command.details().isBlank()) {
      throw new IllegalArgumentException("Registered issue details must not be empty");
    }
    if (command.details().length() > RegisteredIssue.DETAILS_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Registered issue details must not exceed "
              + RegisteredIssue.DETAILS_MAX_LENGTH
              + " characters");
    }

    RegisteredIssue issue =
        registeredIssueRepository
            .findById(command.issueId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Registered issue not found: " + command.issueId()));

    SnowflakeId scrumTeamId = issue.getScrumTeamId();
    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(scrumTeamId)
            .orElseThrow(
                () -> new IllegalArgumentException("Scrum team not found: " + scrumTeamId));

    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException("Not a team member");
    }

    LocalDateTime now = LocalDateTime.now(clock);
    issue.update(
        command.title(),
        command.details(),
        command.impact(),
        command.background(),
        command.status(),
        command.urgency(),
        now);
    issue = registeredIssueRepository.save(issue);
    eventPublisher.publishEvent(
        new IssueUpdated(
            issue.getId(),
            issue.getScrumTeamId(),
            issue.getTitle(),
            command.actorEmployeeId(),
            issue.getStatus(),
            issue.getUrgency(),
            now));
    return issue.getId();
  }
}
