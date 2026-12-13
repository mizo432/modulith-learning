package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.supporting.snowflake.SnowflakeId;

/** リリースノートの更新系API（UC-AD-004 リリースノートを作成する）。 */
@RestController
class ReleaseNoteCommandController {

  private final CreateReleaseNoteCommandService createReleaseNoteCommandService;
  private final ReleaseNoteQueryService releaseNoteQueryService;

  ReleaseNoteCommandController(
      CreateReleaseNoteCommandService createReleaseNoteCommandService,
      ReleaseNoteQueryService releaseNoteQueryService) {
    this.createReleaseNoteCommandService = createReleaseNoteCommandService;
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
    ReleaseNote note = releaseNoteQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED).body(ReleaseNoteResponse.from(note));
  }
}
