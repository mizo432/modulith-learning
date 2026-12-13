package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の参照系API（UC-SR-001 代替フロー2a 現在の状態を表示する、UC-SR-005 Sprint成果を確認する、UC-SR-008
 * 未分類のフィードバック一覧、UC-SR-009 未評価のフィードバック一覧、UC-SR-014 Sprint Review結果を確認する）。
 */
@RestController
class SprintReviewQueryController {

  private final SprintReviewQueryService sprintReviewQueryService;

  SprintReviewQueryController(SprintReviewQueryService sprintReviewQueryService) {
    this.sprintReviewQueryService = sprintReviewQueryService;
  }

  /** 対象 Sprint の Sprint Review を返す。未開始なら 404。 */
  @GetMapping("/api/v1/sprints/{sprintId}/sprint-review")
  public ResponseEntity<SprintReviewResponse> getSprintReview(@PathVariable String sprintId) {
    SnowflakeId id = RequestIds.of(sprintId);
    return ResponseEntity.ok(
        SprintReviewResponse.from(
            requireSprintReview(sprintReviewQueryService.findBySprintId(id), id)));
  }

  /**
   * 対象 Sprint の成果を返す（UC-SR-005 Sprint成果を確認する）。未開始なら 404、準備前なら 409。
   */
  @GetMapping("/api/v1/sprints/{sprintId}/sprint-review/outcome")
  public ResponseEntity<SprintOutcomeResponse> getSprintOutcome(@PathVariable String sprintId) {
    SnowflakeId id = RequestIds.of(sprintId);
    return ResponseEntity.ok(
        SprintOutcomeResponse.from(
            requireSprintReview(sprintReviewQueryService.findOutcomeBySprintId(id), id)));
  }

  /**
   * 対象 Sprint の Sprint Review の未分類のフィードバックを、記録日時の順に返す（UC-SR-008 基本フロー2・4）。未開始なら 404。
   */
  @GetMapping("/api/v1/sprints/{sprintId}/sprint-review/feedbacks/unclassified")
  public ResponseEntity<List<ReviewFeedbackResponse>> getUnclassifiedFeedbacks(
      @PathVariable String sprintId) {
    SnowflakeId id = RequestIds.of(sprintId);
    return ResponseEntity.ok(
        requireSprintReview(sprintReviewQueryService.findUnclassifiedFeedbacksBySprintId(id), id)
            .stream()
            .map(ReviewFeedbackResponse::from)
            .toList());
  }

  /**
   * 対象 Sprint の Sprint Review の未評価（対応方針が未決定）のフィードバックを、記録日時の順に返す（UC-SR-009 基本フロー2・3）。
   * 未開始なら 404。
   */
  @GetMapping("/api/v1/sprints/{sprintId}/sprint-review/feedbacks/undecided")
  public ResponseEntity<List<ReviewFeedbackResponse>> getUndecidedFeedbacks(
      @PathVariable String sprintId) {
    SnowflakeId id = RequestIds.of(sprintId);
    return ResponseEntity.ok(
        requireSprintReview(sprintReviewQueryService.findUndecidedFeedbacksBySprintId(id), id)
            .stream()
            .map(ReviewFeedbackResponse::from)
            .toList());
  }

  /**
   * 対象 Sprint の完了した Sprint Review の結果を返す（UC-SR-014 基本フロー3〜12、代替フロー8a）。未開始なら 404、完了前なら 409。
   */
  @GetMapping("/api/v1/sprints/{sprintId}/sprint-review/result")
  public ResponseEntity<SprintReviewResultResponse> getSprintReviewResult(
      @PathVariable String sprintId) {
    SnowflakeId id = RequestIds.of(sprintId);
    return ResponseEntity.ok(
        SprintReviewResultResponse.from(
            requireSprintReview(sprintReviewQueryService.findResultBySprintId(id), id)));
  }

  /**
   * 指定した複数の Sprint の Sprint Review の結果を、指定した順に返す（UC-SR-014 代替フロー2a 複数の Sprint Review の比較）。
   * 未開始の Sprint を含めば 404、完了前の Sprint Review を含めば 409。
   */
  @GetMapping("/api/v1/sprint-reviews/results")
  public ResponseEntity<List<SprintReviewResultResponse>> getSprintReviewResults(
      @RequestParam List<String> sprintIds) {
    List<SnowflakeId> ids = sprintIds.stream().map(RequestIds::of).toList();
    return ResponseEntity.ok(
        sprintReviewQueryService.findResultsBySprintIds(ids).stream()
            .map(SprintReviewResultResponse::from)
            .toList());
  }

  /** 照会結果を返す。Sprint Review が開始されていない（照会結果がない）場合は 404 とする。 */
  private static <T> T requireSprintReview(Optional<T> found, SnowflakeId sprintId) {
    return found.orElseThrow(
        () -> new EntityNotFoundException("Sprint Review not found for sprint: " + sprintId.value()));
  }
}
