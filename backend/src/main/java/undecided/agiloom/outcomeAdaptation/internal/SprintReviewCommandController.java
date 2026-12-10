package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Review のコマンド系API（UC-SR-001 Sprint Reviewを開始する）。 */
@RestController
class SprintReviewCommandController {

  private final StartSprintReviewCommandService startSprintReviewCommandService;
  private final SprintReviewQueryService sprintReviewQueryService;

  SprintReviewCommandController(
      StartSprintReviewCommandService startSprintReviewCommandService,
      SprintReviewQueryService sprintReviewQueryService) {
    this.startSprintReviewCommandService = startSprintReviewCommandService;
    this.sprintReviewQueryService = sprintReviewQueryService;
  }

  /** 対象 Sprint の Sprint Review を開始する。 */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review")
  public ResponseEntity<SprintReviewResponse> startSprintReview(
      @PathVariable String sprintId, @Valid @RequestBody StartSprintReviewRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（数値でなければ 400）
    StartSprintReviewCommand command =
        new StartSprintReviewCommand(
            idOf(sprintId), idOf(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = startSprintReviewCommandService.execute(command);
    SprintReview review = sprintReviewQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(SprintReviewResponse.from(review));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
