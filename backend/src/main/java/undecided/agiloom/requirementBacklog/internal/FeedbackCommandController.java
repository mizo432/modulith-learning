package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class FeedbackCommandController {

  private final CreateFeedbackCommandService createFeedbackCommandService;
  private final FeedbackQueryService feedbackQueryService;
  private final FeedbackResponseConverter feedbackResponseConverter;

  FeedbackCommandController(
      CreateFeedbackCommandService createFeedbackCommandService,
      FeedbackQueryService feedbackQueryService,
      FeedbackResponseConverter feedbackResponseConverter) {
    this.createFeedbackCommandService = createFeedbackCommandService;
    this.feedbackQueryService = feedbackQueryService;
    this.feedbackResponseConverter = feedbackResponseConverter;
  }

  @PostMapping("/api/v1/feedbacks")
  ResponseEntity<FeedbackResponse> createFeedback(@Valid @RequestBody CreateFeedbackRequest request) {
    CreateFeedbackCommand command =
        CreateFeedbackCommand.builder()
            .scrumTeamId(SnowflakeId.of(Long.parseLong(request.getScrumTeamId())))
            .content(request.getContent())
            .rating(request.getRating())
            .problemId(
                request.getProblemId() == null || request.getProblemId().isBlank()
                    ? null
                    : SnowflakeId.of(Long.parseLong(request.getProblemId())))
            .actorEmployeeId(SnowflakeId.of(Long.parseLong(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = createFeedbackCommandService.execute(command);
    Feedback feedback = feedbackQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(201).body(feedbackResponseConverter.toFeedbackResponse(feedback));
  }
}
