package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * レトロスペクティブの参照系API（UC-AD-018 レトロスペクティブを参照する）。参照は関連アクター ACT-01〜ACT-05 の全員に許すため、
 * 操作者を受け取らない（docs/plans/issue-791-plan.md X2）。
 */
@RestController
class RetrospectiveQueryController {

  private final RetrospectiveQueryService retrospectiveQueryService;

  RetrospectiveQueryController(RetrospectiveQueryService retrospectiveQueryService) {
    this.retrospectiveQueryService = retrospectiveQueryService;
  }

  /**
   * レトロスペクティブの一覧を返す（UC-AD-018 基本フロー2）。基本フローにスプリントを選ぶ手順がないため、スプリントの下ではなく全件を
   * 返す。レトロスペクティブがなければ空の配列を返す。
   */
  @GetMapping("/api/v1/retrospectives")
  public ResponseEntity<List<RetrospectiveResponse>> listRetrospectives() {
    return ResponseEntity.ok(
        retrospectiveQueryService.findAll().stream().map(RetrospectiveResponse::from).toList());
  }

  /**
   * スプリントのレトロスペクティブを返す（UC-AD-018 基本フロー3・4）。スプリントとレトロスペクティブは 1 対 1 のため、記録 API と同じ
   * 単数形のパスにする。レトロスペクティブがなければ 404。
   */
  @GetMapping("/api/v1/sprints/{sprintId}/retrospective")
  public ResponseEntity<RetrospectiveResponse> getRetrospective(@PathVariable String sprintId) {
    return ResponseEntity.ok(
        RetrospectiveResponse.from(retrospectiveQueryService.getBySprintId(RequestIds.of(sprintId))));
  }
}
