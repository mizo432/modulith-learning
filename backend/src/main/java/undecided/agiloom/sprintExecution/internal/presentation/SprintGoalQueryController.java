package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.query.SprintGoalQueryService;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Goal の参照系API（UC-SR-001 基本フロー3 Sprint Goal を確認する）。 */
@RestController
public class SprintGoalQueryController {

  private final SprintGoalQueryService sprintGoalQueryService;

  public SprintGoalQueryController(SprintGoalQueryService sprintGoalQueryService) {
    this.sprintGoalQueryService = sprintGoalQueryService;
  }

  /** スプリントの Sprint Goal を返す。未設定なら 404。 */
  @GetMapping("/api/v1/sprints/{sprintId}/goal")
  public ResponseEntity<SprintGoalResponse> getSprintGoal(@PathVariable String sprintId) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（数値でなければ 400）
    SnowflakeId id = SnowflakeId.of(Long.parseLong(sprintId));
    return sprintGoalQueryService
        .findBySprintId(id)
        .map(goal -> ResponseEntity.ok(SprintGoalResponse.from(goal)))
        .orElseThrow(
            () -> new EntityNotFoundException("Sprint Goal not found for sprint: " + id.value()));
  }
}
