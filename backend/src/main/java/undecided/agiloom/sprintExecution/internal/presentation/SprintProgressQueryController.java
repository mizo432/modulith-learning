package undecided.agiloom.sprintExecution.internal.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.query.SprintProgressQueryService;
import undecided.supporting.snowflake.SnowflakeId;

/** スプリント進捗の参照系API（UC-SP-014 スプリント進捗を確認する）。 */
@RestController
public class SprintProgressQueryController {

  private final SprintProgressQueryService sprintProgressQueryService;

  public SprintProgressQueryController(SprintProgressQueryService sprintProgressQueryService) {
    this.sprintProgressQueryService = sprintProgressQueryService;
  }

  /** スプリントの作業状態・リスク・依存関係を返す。 */
  @GetMapping("/api/v1/sprints/{sprintId}/progress")
  public ResponseEntity<SprintProgressResponse> getProgress(@PathVariable String sprintId) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（数値でなければ 400）
    SnowflakeId id = SnowflakeId.of(Long.parseLong(sprintId));
    return ResponseEntity.ok(SprintProgressResponse.from(sprintProgressQueryService.getProgress(id)));
  }
}
