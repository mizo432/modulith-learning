package undecided.agiloom.requirementBacklog.internal;

import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.Feedback;

/**
 * フィードバックエンティティを FeedbackResponse DTO に変換するコンバーターです。
 */
@Component
class FeedbackResponseConverter {

  FeedbackResponse toFeedbackResponse(Feedback feedback) {
    return FeedbackResponse.builder()
        .id(feedback.getId())
        .scrumTeamId(String.valueOf(feedback.getScrumTeamId().value()))
        .content(feedback.getContent())
        .rating(feedback.getRating())
        .problemId(
            feedback.getProblemId() != null
                ? String.valueOf(feedback.getProblemId().value())
                : null)
        .category(feedback.getCategory() != null ? feedback.getCategory().name() : null)
        .status(feedback.getStatus().name())
        .handlingReason(feedback.getHandlingReason())
        .submitterEmployeeId(String.valueOf(feedback.getSubmitterEmployeeId().value()))
        .createdAt(feedback.getCreatedAt())
        .updatedAt(feedback.getUpdatedAt())
        .build();
  }
}
