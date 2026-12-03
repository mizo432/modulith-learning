package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class FeedbackCommandController {

  private final CreateFeedbackCommandService createFeedbackCommandService;
  private final UpdateFeedbackCommandService updateFeedbackCommandService;
  private final FeedbackQueryService feedbackQueryService;
  private final FeedbackResponseConverter feedbackResponseConverter;

  FeedbackCommandController(
      CreateFeedbackCommandService createFeedbackCommandService,
      UpdateFeedbackCommandService updateFeedbackCommandService,
      FeedbackQueryService feedbackQueryService,
      FeedbackResponseConverter feedbackResponseConverter) {
    this.createFeedbackCommandService = createFeedbackCommandService;
    this.updateFeedbackCommandService = updateFeedbackCommandService;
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
            .category(request.getCategory())
            .actorEmployeeId(SnowflakeId.of(Long.parseLong(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = createFeedbackCommandService.execute(command);
    Feedback feedback = feedbackQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(201).body(feedbackResponseConverter.toFeedbackResponse(feedback));
  }

  @PatchMapping("/api/v1/feedbacks/{feedbackId}")
  ResponseEntity<FeedbackResponse> updateFeedback(
      @PathVariable String feedbackId, @Valid @RequestBody UpdateFeedbackRequest request) {
    UpdateFeedbackCommand command =
        UpdateFeedbackCommand.builder()
            .feedbackId(SnowflakeId.of(Long.parseLong(feedbackId)))
            .status(request.getStatus())
            .handlingReason(request.getHandlingReason())
            .category(request.getCategory())
            .actorEmployeeId(SnowflakeId.of(Long.parseLong(request.getActorEmployeeId())))
            .build();

    updateFeedbackCommandService.execute(command);
    Feedback feedback = feedbackQueryService.findById(command.feedbackId()).orElseThrow();
    return ResponseEntity.ok(feedbackResponseConverter.toFeedbackResponse(feedback));
  }
}
