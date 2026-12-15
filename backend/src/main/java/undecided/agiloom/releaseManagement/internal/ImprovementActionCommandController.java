package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.supporting.snowflake.SnowflakeId;

/** 改善アクション（INF-AD-09）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class ImprovementActionCommandController {

  private final RecordImprovementActionCommandService recordImprovementActionCommandService;
  private final ImprovementActionQueryService improvementActionQueryService;

  ImprovementActionCommandController(
      RecordImprovementActionCommandService recordImprovementActionCommandService,
      ImprovementActionQueryService improvementActionQueryService) {
    this.recordImprovementActionCommandService = recordImprovementActionCommandService;
    this.improvementActionQueryService = improvementActionQueryService;
  }

  /**
   * レトロスペクティブに改善アクションを記録し、201 で未着手の改善アクションを返す（UC-AD-019）。1 つのレトロスペクティブに複数の
   * 改善アクションが付くため複数形のパスにする（docs/plans/issue-792-plan.md R3）。
   */
  @PostMapping("/api/v1/retrospectives/{retrospectiveId}/improvement-actions")
  public ResponseEntity<ImprovementActionResponse> recordImprovementAction(
      @PathVariable String retrospectiveId,
      @Valid @RequestBody RecordImprovementActionRequest request) {
    RecordImprovementActionCommand command =
        new RecordImprovementActionCommand(
            RequestIds.of(retrospectiveId),
            Objects.requireNonNull(request.getName()),
            Objects.requireNonNull(request.getContent()),
            Objects.requireNonNull(request.getAssignee()),
            Objects.requireNonNull(request.getDueDate()),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = recordImprovementActionCommandService.execute(command);
    ImprovementAction action = improvementActionQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED).body(ImprovementActionResponse.from(action));
  }
}
