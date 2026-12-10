package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Review の参照系API（UC-SR-001 代替フロー2a 現在の状態を表示する）。 */
@RestController
class SprintReviewQueryController {

  private final SprintReviewQueryService sprintReviewQueryService;

  SprintReviewQueryController(SprintReviewQueryService sprintReviewQueryService) {
    this.sprintReviewQueryService = sprintReviewQueryService;
  }

  /** 対象 Sprint の Sprint Review を返す。未開始なら 404。 */
  @GetMapping("/api/v1/sprints/{sprintId}/sprint-review")
  public ResponseEntity<SprintReviewResponse> getSprintReview(@PathVariable String sprintId) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（数値でなければ 400）
    SnowflakeId id = SnowflakeId.of(Long.parseLong(sprintId));
    return sprintReviewQueryService
        .findBySprintId(id)
        .map(review -> ResponseEntity.ok(SprintReviewResponse.from(review)))
        .orElseThrow(
            () -> new EntityNotFoundException("Sprint Review not found for sprint: " + id.value()));
  }
}
