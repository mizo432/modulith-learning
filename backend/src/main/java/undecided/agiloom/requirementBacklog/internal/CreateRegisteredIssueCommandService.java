package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.IssueRegistered;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 課題登録サービス（UC-BL-001）。
 *
 * <p>課題名と詳細は必須で、詳細は2000文字以内です。登録はスクラムチームメンバーのみ可能です。
 * 状態は未対応で登録され、緊急度は任意で指定できます。
 * 登録後に EVT-BL-001「課題が登録された」を発行します。
 */
@Service
@Transactional
class CreateRegisteredIssueCommandService {

  private final RegisteredIssueRepository registeredIssueRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  CreateRegisteredIssueCommandService(
      @NonNull RegisteredIssueRepository registeredIssueRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.registeredIssueRepository = registeredIssueRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 課題を登録します。
   *
   * @param command 登録コマンド
   * @return 登録された課題のID
   */
  public SnowflakeId execute(@NonNull CreateRegisteredIssueCommand command) {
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

    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(command.scrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Scrum team not found: " + command.scrumTeamId()));

    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException("Not a team member");
    }

    LocalDateTime now = LocalDateTime.now(clock);
    RegisteredIssue issue =
        RegisteredIssue.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .scrumTeamId(command.scrumTeamId())
            .title(command.title())
            .details(command.details())
            .impact(command.impact())
            .background(command.background())
            .urgency(command.urgency())
            .registrantEmployeeId(command.actorEmployeeId())
            .createdAt(now)
            .updatedAt(now)
            .build();
    issue = registeredIssueRepository.save(issue);
    eventPublisher.publishEvent(
        new IssueRegistered(
            issue.getId(),
            issue.getScrumTeamId(),
            issue.getTitle(),
            issue.getRegistrantEmployeeId(),
            now));
    return issue.getId();
  }
}
