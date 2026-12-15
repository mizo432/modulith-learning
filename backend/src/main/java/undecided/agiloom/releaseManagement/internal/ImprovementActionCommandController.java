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
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.supporting.snowflake.SnowflakeId;

/** 改善アクション（INF-AD-09）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class ImprovementActionCommandController {

  private final RecordImprovementActionCommandService recordImprovementActionCommandService;
  private final UpdateImprovementActionCommandService updateImprovementActionCommandService;
  private final ImprovementActionQueryService improvementActionQueryService;

  ImprovementActionCommandController(
      RecordImprovementActionCommandService recordImprovementActionCommandService,
      UpdateImprovementActionCommandService updateImprovementActionCommandService,
      ImprovementActionQueryService improvementActionQueryService) {
    this.recordImprovementActionCommandService = recordImprovementActionCommandService;
    this.updateImprovementActionCommandService = updateImprovementActionCommandService;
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
    return ResponseEntity.status(HttpStatus.CREATED).body(responseOf(id));
  }

  /**
   * レトロスペクティブに属する改善アクションの進捗と状態を修正し、200 で更新後の改善アクションを返す（UC-AD-020）。記録と同じ
   * レトロスペクティブの下のパスに改善アクションの ID を付ける。
   */
  @PutMapping("/api/v1/retrospectives/{retrospectiveId}/improvement-actions/{improvementActionId}")
  public ResponseEntity<ImprovementActionResponse> updateImprovementAction(
      @PathVariable String retrospectiveId,
      @PathVariable String improvementActionId,
      @Valid @RequestBody UpdateImprovementActionRequest request) {
    UpdateImprovementActionCommand command =
        new UpdateImprovementActionCommand(
            RequestIds.of(retrospectiveId),
            RequestIds.of(improvementActionId),
            Objects.requireNonNull(request.getProgress()),
            Objects.requireNonNull(request.getStatus()),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = updateImprovementActionCommandService.execute(command);
    return ResponseEntity.ok(responseOf(id));
  }

  /** 保存した改善アクションを ID で読み直し、応答に変換する。 */
  private ImprovementActionResponse responseOf(SnowflakeId id) {
    ImprovementAction action = improvementActionQueryService.findById(id).orElseThrow();
    return ImprovementActionResponse.from(action);
  }
}
