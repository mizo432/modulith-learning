package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * フィードバックの参照系API（UC-AD-016 フィードバックを参照する）。requirementBacklog の FeedbackQueryController と Bean 名・
 * パスが衝突しないよう、ReleaseFeedback で始まる名前と /api/v1/release-feedbacks のパスにする（docs/plans/issue-788-plan.md F6）。
 */
@RestController
class ReleaseFeedbackQueryController {

  private final ReleaseFeedbackQueryService releaseFeedbackQueryService;

  ReleaseFeedbackQueryController(ReleaseFeedbackQueryService releaseFeedbackQueryService) {
    this.releaseFeedbackQueryService = releaseFeedbackQueryService;
  }

  /**
   * フィードバックの一覧を返す（UC-AD-016 基本フロー2）。基本フローに計画を選ぶ手順がないため、計画の下ではなく全件を返す。
   * フィードバックがなければ空の配列を返す。
   */
  @GetMapping("/api/v1/release-feedbacks")
  public ResponseEntity<List<ReleaseFeedbackResponse>> listFeedbacks() {
    return ResponseEntity.ok(
        releaseFeedbackQueryService.findAll().stream().map(ReleaseFeedbackResponse::from).toList());
  }

  /**
   * フィードバックを返す（UC-AD-016 基本フロー3・4）。収集 API と同じ計画の下のパスにする。計画または計画に属するフィードバックが
   * 存在しなければ 404。
   */
  @GetMapping("/api/v1/release-plans/{releasePlanId}/feedbacks/{feedbackId}")
  public ResponseEntity<ReleaseFeedbackResponse> getFeedback(
      @PathVariable String releasePlanId, @PathVariable String feedbackId) {
    return ResponseEntity.ok(
        ReleaseFeedbackResponse.from(
            releaseFeedbackQueryService.getByReleasePlanIdAndId(
                RequestIds.of(releasePlanId), RequestIds.of(feedbackId))));
  }
}
