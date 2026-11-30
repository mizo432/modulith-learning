package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class FeedbackQueryController {

  private final FeedbackQueryService feedbackQueryService;
  private final FeedbackResponseConverter feedbackResponseConverter;

  FeedbackQueryController(
      FeedbackQueryService feedbackQueryService, FeedbackResponseConverter feedbackResponseConverter) {
    this.feedbackQueryService = feedbackQueryService;
    this.feedbackResponseConverter = feedbackResponseConverter;
  }

  @GetMapping("/api/v1/feedbacks")
  @Transactional(readOnly = true)
  List<FeedbackResponse> getFeedbacks(@RequestParam String scrumTeamId) {
    SnowflakeId teamId = SnowflakeId.of(Long.parseLong(scrumTeamId));
    List<Feedback> feedbacks = feedbackQueryService.findByScrumTeamId(teamId);
    return feedbacks.stream().map(feedbackResponseConverter::toFeedbackResponse).toList();
  }

  @GetMapping("/api/v1/feedbacks/{id}")
  @Transactional(readOnly = true)
  FeedbackResponse getFeedback(@PathVariable String id) {
    SnowflakeId feedbackId = SnowflakeId.of(Long.parseLong(id));
    Feedback feedback =
        feedbackQueryService
            .findById(feedbackId)
            .orElseThrow(() -> new IllegalArgumentException("Feedback not found: " + feedbackId));
    return feedbackResponseConverter.toFeedbackResponse(feedback);
  }
}
