package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.ConfirmIncrementCommand;
import undecided.agiloom.sprintExecution.internal.command.ConfirmIncrementCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintBacklogItemQueryService;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Board（SCR-015）のインクリメント完成確認API（UC-SP-015 インクリメントを完成確認する）。 */
@RestController
public class IncrementConfirmationCommandController {

  private final ConfirmIncrementCommandService confirmIncrementCommandService;
  private final SprintBacklogItemQueryService sprintBacklogItemQueryService;

  public IncrementConfirmationCommandController(
      ConfirmIncrementCommandService confirmIncrementCommandService,
      SprintBacklogItemQueryService sprintBacklogItemQueryService) {
    this.confirmIncrementCommandService = confirmIncrementCommandService;
    this.sprintBacklogItemQueryService = sprintBacklogItemQueryService;
  }

  /** Sprint Backlog項目のインクリメントを完成確認し、完了後の項目を返す。 */
  @PostMapping(
      "/api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/increment-confirmation")
  public ResponseEntity<SprintBacklogItemResponse> confirmIncrement(
      @PathVariable String sprintId,
      @PathVariable String sprintBacklogItemId,
      @Valid @RequestBody ConfirmIncrementRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、既存のスプリント API と同じく文字列で受けて変換する
    ConfirmIncrementCommand command =
        ConfirmIncrementCommand.builder()
            .sprintId(idOf(sprintId))
            .sprintBacklogItemId(idOf(sprintBacklogItemId))
            .definitionOfDoneSatisfied(request.getDefinitionOfDoneSatisfied())
            .confirmationNotes(request.getConfirmationNotes())
            .actorEmployeeId(idOf(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = confirmIncrementCommandService.execute(command);
    SprintBacklogItem item = sprintBacklogItemQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(SprintBacklogItemResponse.from(item));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
