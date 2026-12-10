package undecided.agiloom.sprintExecution.internal.presentation;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.query.SprintBacklogItemQueryService;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Backlog項目の参照系API（UC-SR-001 基本フロー3・4 計画内容と完了・未完了を確認する）。 */
@RestController
public class SprintBacklogItemQueryController {

  private final SprintBacklogItemQueryService sprintBacklogItemQueryService;

  public SprintBacklogItemQueryController(
      SprintBacklogItemQueryService sprintBacklogItemQueryService) {
    this.sprintBacklogItemQueryService = sprintBacklogItemQueryService;
  }

  /** スプリントの Sprint Backlog項目一覧を返す（論理削除済みは除く）。完了・未完了は status で分かる。 */
  @GetMapping("/api/v1/sprints/{sprintId}/backlog-items")
  public ResponseEntity<List<SprintBacklogItemResponse>> listSprintBacklogItems(
      @PathVariable String sprintId) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（数値でなければ 400）
    SnowflakeId id = SnowflakeId.of(Long.parseLong(sprintId));
    List<SprintBacklogItemResponse> body =
        sprintBacklogItemQueryService.findAllBySprintId(id).stream()
            .map(SprintBacklogItemResponse::from)
            .toList();
    return ResponseEntity.ok(body);
  }
}
