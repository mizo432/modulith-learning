package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.agiloom.requirementBacklog.spi.FeedbackRegistered;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * フィードバック登録サービス（UC-BL-004）。
 *
 * <p>内容は必須で、2000文字以内です。評価と関連する課題は任意です。
 * 登録はスクラムチームメンバーのみ可能です。状態は「新規」で登録され、
 * 登録後に EVT-BL-003「フィードバックが登録された」を発行します。
 */
@Service
@Transactional
class CreateFeedbackCommandService {

  private final FeedbackRepository feedbackRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  CreateFeedbackCommandService(
      @NonNull FeedbackRepository feedbackRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.feedbackRepository = feedbackRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * フィードバックを登録します。
   *
   * @param command 登録コマンド
   * @return 登録されたフィードバックのID
   */
  public SnowflakeId execute(@NonNull CreateFeedbackCommand command) {
    if (command.content().isBlank()) {
      throw new IllegalArgumentException("Feedback content must not be empty");
    }
    if (command.content().length() > Feedback.CONTENT_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Feedback content must not exceed " + Feedback.CONTENT_MAX_LENGTH + " characters");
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
    Feedback feedback =
        Feedback.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .scrumTeamId(command.scrumTeamId())
            .content(command.content())
            .rating(command.rating())
            .problemId(command.problemId())
            .category(command.category())
            .submitterEmployeeId(command.actorEmployeeId())
            .createdAt(now)
            .updatedAt(now)
            .build();
    feedback = feedbackRepository.save(feedback);
    eventPublisher.publishEvent(
        new FeedbackRegistered(
            feedback.getId(),
            feedback.getScrumTeamId(),
            feedback.getContent(),
            feedback.getSubmitterEmployeeId(),
            feedback.getRating(),
            feedback.getCategory(),
            now));
    return feedback.getId();
  }
}
