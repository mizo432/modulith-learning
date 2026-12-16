package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 改善アクションの参照系API（UC-AD-021 改善アクションを参照する）。参照は関連アクター ACT-01〜ACT-05 の全員に許すため、操作者を
 * 受け取らない（docs/plans/issue-794-plan.md V2）。
 */
@RestController
class ImprovementActionQueryController {

  private final ImprovementActionQueryService improvementActionQueryService;

  ImprovementActionQueryController(ImprovementActionQueryService improvementActionQueryService) {
    this.improvementActionQueryService = improvementActionQueryService;
  }

  /**
   * 改善アクションの一覧を返す（UC-AD-021 基本フロー2）。基本フローにレトロスペクティブを選ぶ手順がないため、レトロスペクティブの
   * 下ではなく全件を返す。改善アクションがなければ空の配列を返す。
   */
  @GetMapping("/api/v1/improvement-actions")
  public ResponseEntity<List<ImprovementActionResponse>> listImprovementActions() {
    return ResponseEntity.ok(
        improvementActionQueryService.findAll().stream()
            .map(ImprovementActionResponse::from)
            .toList());
  }

  /**
   * 改善アクションを返す（UC-AD-021 基本フロー3・4）。更新 API と同じレトロスペクティブの下のパスにする。レトロスペクティブまたは
   * レトロスペクティブに属する改善アクションが存在しなければ 404。
   */
  @GetMapping("/api/v1/retrospectives/{retrospectiveId}/improvement-actions/{improvementActionId}")
  public ResponseEntity<ImprovementActionResponse> getImprovementAction(
      @PathVariable String retrospectiveId, @PathVariable String improvementActionId) {
    return ResponseEntity.ok(
        ImprovementActionResponse.from(
            improvementActionQueryService.getByRetrospectiveIdAndId(
                RequestIds.of(retrospectiveId), RequestIds.of(improvementActionId))));
  }
}
