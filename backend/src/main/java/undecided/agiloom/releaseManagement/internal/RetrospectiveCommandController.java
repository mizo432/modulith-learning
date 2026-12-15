package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/** レトロスペクティブ（INF-AD-08）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class RetrospectiveCommandController {

  private final RecordRetrospectiveCommandService recordRetrospectiveCommandService;
  private final RetrospectiveQueryService retrospectiveQueryService;

  RetrospectiveCommandController(
      RecordRetrospectiveCommandService recordRetrospectiveCommandService,
      RetrospectiveQueryService retrospectiveQueryService) {
    this.recordRetrospectiveCommandService = recordRetrospectiveCommandService;
    this.retrospectiveQueryService = retrospectiveQueryService;
  }

  /**
   * スプリントのレトロスペクティブを記録し、201 で記録済のレトロスペクティブを返す（UC-AD-017）。スプリントとレトロスペクティブは
   * 1 対 1 のため単数形のパスにする（docs/plans/issue-790-plan.md）。
   */
  @PostMapping("/api/v1/sprints/{sprintId}/retrospective")
  public ResponseEntity<RetrospectiveResponse> recordRetrospective(
      @PathVariable String sprintId, @Valid @RequestBody RecordRetrospectiveRequest request) {
    RecordRetrospectiveCommand command =
        new RecordRetrospectiveCommand(
            RequestIds.of(sprintId),
            Objects.requireNonNull(request.getHeldAt()),
            request.getKeep(),
            request.getProblem(),
            request.getTryItem(),
            request.getParticipantCount(),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = recordRetrospectiveCommandService.execute(command);
    Retrospective retrospective = retrospectiveQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED).body(RetrospectiveResponse.from(retrospective));
  }
}
