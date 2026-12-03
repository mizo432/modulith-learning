package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.agiloom.requirementBacklog.spi.FeedbackUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック更新サービス（UC-BL-005）。
 *
 * <p>対応状況（必須）と判断理由（任意、1000文字以内）を更新します。
 * 更新はスクラムチームメンバーのみ可能です。
 * 更新後に EVT-BL-004「フィードバックが更新された」を発行します。
 */
@Service
@Transactional
class UpdateFeedbackCommandService {

  private final FeedbackRepository feedbackRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateFeedbackCommandService(
      @NonNull FeedbackRepository feedbackRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.feedbackRepository = feedbackRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * フィードバックを更新します。
   *
   * @param command 更新コマンド
   */
  public void execute(@NonNull UpdateFeedbackCommand command) {
    if (command.handlingReason() != null
        && command.handlingReason().length() > Feedback.HANDLING_REASON_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Feedback handling reason must not exceed "
              + Feedback.HANDLING_REASON_MAX_LENGTH
              + " characters");
    }

    Feedback feedback =
        feedbackRepository
            .findById(command.feedbackId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Feedback not found: " + command.feedbackId()));

    SnowflakeId scrumTeamId = feedback.getScrumTeamId();
    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(scrumTeamId)
            .orElseThrow(
                () -> new IllegalArgumentException("Scrum team not found: " + scrumTeamId));

    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException("Not a team member");
    }

    LocalDateTime now = LocalDateTime.now(clock);
    feedback.updateStatus(command.status(), command.handlingReason(), now);
    feedback.updateCategory(command.category(), now);
    feedback = feedbackRepository.save(feedback);
    eventPublisher.publishEvent(
        new FeedbackUpdated(
            feedback.getId(),
            feedback.getScrumTeamId(),
            feedback.getStatus(),
            feedback.getHandlingReason(),
            command.actorEmployeeId(),
            now));
  }
}
