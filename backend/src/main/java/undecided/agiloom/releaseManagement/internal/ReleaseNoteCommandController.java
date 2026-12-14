package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.supporting.snowflake.SnowflakeId;

/** リリースノートの更新系API（UC-AD-004 リリースノートを作成する、UC-AD-005 リリースノートを更新する）。 */
@RestController
class ReleaseNoteCommandController {

  private final CreateReleaseNoteCommandService createReleaseNoteCommandService;
  private final UpdateReleaseNoteCommandService updateReleaseNoteCommandService;
  private final ReleaseNoteQueryService releaseNoteQueryService;

  ReleaseNoteCommandController(
      CreateReleaseNoteCommandService createReleaseNoteCommandService,
      UpdateReleaseNoteCommandService updateReleaseNoteCommandService,
      ReleaseNoteQueryService releaseNoteQueryService) {
    this.createReleaseNoteCommandService = createReleaseNoteCommandService;
    this.updateReleaseNoteCommandService = updateReleaseNoteCommandService;
    this.releaseNoteQueryService = releaseNoteQueryService;
  }

  /** リリース計画のリリースノートを作成し、201 でドラフトのリリースノートを返す。計画とノートは 1 対 1 のため単数形のパスにする。 */
  @PostMapping("/api/v1/release-plans/{releasePlanId}/release-note")
  public ResponseEntity<ReleaseNoteResponse> createReleaseNote(
      @PathVariable String releasePlanId, @Valid @RequestBody CreateReleaseNoteRequest request) {
    CreateReleaseNoteCommand command =
        new CreateReleaseNoteCommand(
            RequestIds.of(releasePlanId),
            Objects.requireNonNull(request.getChanges()),
            request.getKnownIssues(),
            request.getUpgradeInstructions(),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = createReleaseNoteCommandService.execute(command);
    return ResponseEntity.status(HttpStatus.CREATED).body(responseOf(id));
  }

  /**
   * リリース計画のリリースノートの変更内容・既知の問題・アップグレード手順を置き換え、200 で更新後のリリースノートを返す
   * （UC-AD-005）。作成と同じく、計画と 1 対 1 のリソースとして単数形のパスにする。
   */
  @PutMapping("/api/v1/release-plans/{releasePlanId}/release-note")
  public ResponseEntity<ReleaseNoteResponse> updateReleaseNote(
      @PathVariable String releasePlanId, @Valid @RequestBody UpdateReleaseNoteRequest request) {
    UpdateReleaseNoteCommand command =
        new UpdateReleaseNoteCommand(
            RequestIds.of(releasePlanId),
            Objects.requireNonNull(request.getChanges()),
            request.getKnownIssues(),
            request.getUpgradeInstructions(),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = updateReleaseNoteCommandService.execute(command);
    return ResponseEntity.ok(responseOf(id));
  }

  /** 保存したリリースノートを ID で読み直し、応答に変換する。 */
  private ReleaseNoteResponse responseOf(SnowflakeId id) {
    ReleaseNote note = releaseNoteQueryService.findById(id).orElseThrow();
    return ReleaseNoteResponse.from(note);
  }
}
