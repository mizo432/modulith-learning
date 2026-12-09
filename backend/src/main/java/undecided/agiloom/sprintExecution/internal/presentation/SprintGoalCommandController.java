package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.SetSprintGoalCommand;
import undecided.agiloom.sprintExecution.internal.command.SetSprintGoalCommandService;
import undecided.agiloom.sprintExecution.internal.command.UpdateSprintGoalCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateSprintGoalCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintGoalQueryService;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Goalのコマンド系API（UC-SP-004 設定、UC-SP-005 更新）。 */
@RestController
@RequestMapping("/api/v1/sprints/{sprintId}/goal")
public class SprintGoalCommandController {

  private final SetSprintGoalCommandService setSprintGoalCommandService;
  private final UpdateSprintGoalCommandService updateSprintGoalCommandService;
  private final SprintGoalQueryService sprintGoalQueryService;

  public SprintGoalCommandController(
      SetSprintGoalCommandService setSprintGoalCommandService,
      UpdateSprintGoalCommandService updateSprintGoalCommandService,
      SprintGoalQueryService sprintGoalQueryService) {
    this.setSprintGoalCommandService = setSprintGoalCommandService;
    this.updateSprintGoalCommandService = updateSprintGoalCommandService;
    this.sprintGoalQueryService = sprintGoalQueryService;
  }

  /** スプリントに Sprint Goal を設定する。 */
  @PostMapping
  public ResponseEntity<SprintGoalResponse> setSprintGoal(
      @PathVariable String sprintId, @Valid @RequestBody SetSprintGoalRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、既存のスプリント API と同じく文字列で受けて変換する
    SetSprintGoalCommand command =
        SetSprintGoalCommand.builder()
            .sprintId(SnowflakeId.of(Long.parseLong(sprintId)))
            .goalDescription(request.getGoalDescription())
            .relatedItems(request.getRelatedItems())
            .build();

    SnowflakeId id = setSprintGoalCommandService.execute(command);
    SprintGoal sprintGoal = sprintGoalQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(toResponse(sprintGoal));
  }

  /** スプリントの Sprint Goal を全項目更新する（関連項目を省略すると消去する）。 */
  @PutMapping
  public ResponseEntity<SprintGoalResponse> updateSprintGoal(
      @PathVariable String sprintId, @Valid @RequestBody UpdateSprintGoalRequest request) {
    UpdateSprintGoalCommand command =
        UpdateSprintGoalCommand.builder()
            .sprintId(SnowflakeId.of(Long.parseLong(sprintId)))
            .goalDescription(request.getGoalDescription())
            .relatedItems(request.getRelatedItems())
            .build();

    SnowflakeId id = updateSprintGoalCommandService.execute(command);
    SprintGoal sprintGoal = sprintGoalQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(toResponse(sprintGoal));
  }

  private SprintGoalResponse toResponse(SprintGoal sprintGoal) {
    return SprintGoalResponse.builder()
        .id(Objects.requireNonNull(sprintGoal.getId().value()).toString())
        .sprintId(Objects.requireNonNull(sprintGoal.getSprintId().value()).toString())
        .goalDescription(sprintGoal.getGoalDescription())
        .relatedItems(sprintGoal.getRelatedItems())
        .createdAt(sprintGoal.getCreatedAt())
        .updatedAt(sprintGoal.getUpdatedAt())
        .build();
  }
}
