package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.Decision;
import undecided.agiloom.requirementBacklog.spi.DecisionRecorded;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 意思決定記録サービス（UC-BL-022）。
 *
 * <p>決定内容・根拠・決定者は必須で、決定内容は2000文字以内です。影響範囲は任意です。
 * 記録はプロダクトオーナーのみ可能で、決定者はチームメンバーから選びます。
 * 記録後に EVT-BL-016「意思決定が記録された」を発行します。
 */
@Service
@Transactional
class RecordDecisionCommandService {

  private final DecisionRepository decisionRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  RecordDecisionCommandService(
      @NonNull DecisionRepository decisionRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.decisionRepository = decisionRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 意思決定を記録します。
   *
   * @param command 記録コマンド
   * @return 記録された意思決定のID
   */
  public SnowflakeId execute(@NonNull RecordDecisionCommand command) {
    if (command.content().isBlank()) {
      throw new IllegalArgumentException("Decision content must not be empty");
    }
    if (command.content().length() > Decision.CONTENT_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Decision content must not exceed " + Decision.CONTENT_MAX_LENGTH + " characters");
    }
    if (command.rationale().isBlank()) {
      throw new IllegalArgumentException("Decision rationale must not be empty");
    }

    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(command.scrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Scrum team not found: " + command.scrumTeamId()));

    if (!team.isPo(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException(
          "Only the product owner can record a decision");
    }
    if (!team.isTeamMember(command.deciderEmployeeId())) {
      throw new IllegalArgumentException("Decider must be a team member");
    }

    LocalDateTime now = LocalDateTime.now(clock);
    Decision decision =
        Decision.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .scrumTeamId(command.scrumTeamId())
            .content(command.content())
            .rationale(command.rationale())
            .deciderEmployeeId(command.deciderEmployeeId())
            .impactScope(command.impactScope())
            .recorderEmployeeId(command.actorEmployeeId())
            .createdAt(now)
            .updatedAt(now)
            .build();
    decision = decisionRepository.save(decision);
    eventPublisher.publishEvent(
        new DecisionRecorded(
            decision.getId(),
            decision.getScrumTeamId(),
            decision.getContent(),
            decision.getDeciderEmployeeId(),
            decision.getRecorderEmployeeId(),
            now));
    return decision.getId();
  }
}
