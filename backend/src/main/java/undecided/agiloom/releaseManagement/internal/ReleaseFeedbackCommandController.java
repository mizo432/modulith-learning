package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック（INF-AD-07）のコマンド API。各操作の UC はメソッドの Javadoc に書く。requirementBacklog の
 * FeedbackCommandController と Bean 名が衝突しないよう、ReleaseFeedback で始まる名前にする（docs/plans/issue-788-plan.md F6）。
 */
@RestController
class ReleaseFeedbackCommandController {

  private final CollectFeedbackCommandService collectFeedbackCommandService;
  private final ReleaseFeedbackQueryService releaseFeedbackQueryService;

  ReleaseFeedbackCommandController(
      CollectFeedbackCommandService collectFeedbackCommandService,
      ReleaseFeedbackQueryService releaseFeedbackQueryService) {
    this.collectFeedbackCommandService = collectFeedbackCommandService;
    this.releaseFeedbackQueryService = releaseFeedbackQueryService;
  }

  /**
   * リリース計画にフィードバックを収集し、201 で登録したフィードバックを返す（UC-AD-015）。計画とフィードバックは多対1のため、
   * 計画の下の複数形のパスにする。requirementBacklog の API（/api/v1/feedbacks）とは別のパスにする（F6）。
   */
  @PostMapping("/api/v1/release-plans/{releasePlanId}/feedbacks")
  public ResponseEntity<ReleaseFeedbackResponse> collectFeedback(
      @PathVariable String releasePlanId, @Valid @RequestBody CollectFeedbackRequest request) {
    CollectFeedbackCommand command =
        new CollectFeedbackCommand(
            RequestIds.of(releasePlanId),
            Objects.requireNonNull(request.getUserName()),
            Objects.requireNonNull(request.getContent()),
            request.getCategory(),
            request.getImportance());

    SnowflakeId id = collectFeedbackCommandService.execute(command);
    Feedback feedback = releaseFeedbackQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED).body(ReleaseFeedbackResponse.from(feedback));
  }
}
