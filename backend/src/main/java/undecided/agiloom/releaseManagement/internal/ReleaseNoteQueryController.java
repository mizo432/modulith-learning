package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** リリースノートの参照系API（UC-AD-006 リリースノートを参照する）。 */
@RestController
class ReleaseNoteQueryController {

  private final ReleaseNoteQueryService releaseNoteQueryService;

  ReleaseNoteQueryController(ReleaseNoteQueryService releaseNoteQueryService) {
    this.releaseNoteQueryService = releaseNoteQueryService;
  }

  /** リリースノートの一覧を返す（UC-AD-006 基本フロー2）。リリースノートがなければ空の配列を返す。 */
  @GetMapping("/api/v1/release-notes")
  public ResponseEntity<List<ReleaseNoteViewResponse>> listReleaseNotes() {
    return ResponseEntity.ok(
        releaseNoteQueryService.findAll().stream().map(ReleaseNoteViewResponse::from).toList());
  }

  /**
   * リリース計画のリリースノートを返す（UC-AD-006 基本フロー3・4）。作成・更新と同じく、計画と 1 対 1 のリソースとして単数形のパスに
   * する。計画またはリリースノートが存在しなければ 404。
   */
  @GetMapping("/api/v1/release-plans/{releasePlanId}/release-note")
  public ResponseEntity<ReleaseNoteViewResponse> getReleaseNote(
      @PathVariable String releasePlanId) {
    return ResponseEntity.ok(
        ReleaseNoteViewResponse.from(
            releaseNoteQueryService.getByReleasePlanId(RequestIds.of(releasePlanId))));
  }
}
