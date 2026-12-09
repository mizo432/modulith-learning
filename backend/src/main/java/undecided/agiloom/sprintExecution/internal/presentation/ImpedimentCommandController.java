package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.RegisterImpedimentCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterImpedimentCommandService;
import undecided.agiloom.sprintExecution.internal.command.UpdateImpedimentCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateImpedimentCommandService;
import undecided.agiloom.sprintExecution.internal.query.ImpedimentQueryService;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.supporting.snowflake.SnowflakeId;

/** 障害のコマンド系API（UC-SP-009 障害を登録する、UC-SP-010 障害を更新する）。 */
@RestController
public class ImpedimentCommandController {

  private final RegisterImpedimentCommandService registerImpedimentCommandService;
  private final UpdateImpedimentCommandService updateImpedimentCommandService;
  private final ImpedimentQueryService impedimentQueryService;

  public ImpedimentCommandController(
      RegisterImpedimentCommandService registerImpedimentCommandService,
      UpdateImpedimentCommandService updateImpedimentCommandService,
      ImpedimentQueryService impedimentQueryService) {
    this.registerImpedimentCommandService = registerImpedimentCommandService;
    this.updateImpedimentCommandService = updateImpedimentCommandService;
    this.impedimentQueryService = impedimentQueryService;
  }

  /** スプリントに障害を登録する。 */
  @PostMapping("/api/v1/sprints/{sprintId}/impediments")
  public ResponseEntity<ImpedimentResponse> registerImpediment(
      @PathVariable String sprintId, @Valid @RequestBody RegisterImpedimentRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、既存のスプリント API と同じく文字列で受けて変換する
    String assigneeId = request.getAssigneeId();
    RegisterImpedimentCommand command =
        RegisterImpedimentCommand.builder()
            .sprintId(idOf(sprintId))
            .title(request.getTitle())
            .description(request.getDescription())
            .impact(request.getImpact())
            .assigneeId(assigneeId == null ? null : idOf(assigneeId))
            .actorEmployeeId(idOf(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = registerImpedimentCommandService.execute(command);
    Impediment impediment = impedimentQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(toResponse(impediment));
  }

  /** 障害の解消状況・担当を全項目更新する（担当を省略すると未割り当てにする）。 */
  @PutMapping("/api/v1/sprints/{sprintId}/impediments/{impedimentId}")
  public ResponseEntity<ImpedimentResponse> updateImpediment(
      @PathVariable String sprintId,
      @PathVariable String impedimentId,
      @Valid @RequestBody UpdateImpedimentRequest request) {
    String assigneeId = request.getAssigneeId();
    UpdateImpedimentCommand command =
        UpdateImpedimentCommand.builder()
            .sprintId(idOf(sprintId))
            .impedimentId(idOf(impedimentId))
            .status(request.getStatus())
            .assigneeId(assigneeId == null ? null : idOf(assigneeId))
            .actorEmployeeId(idOf(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = updateImpedimentCommandService.execute(command);
    Impediment impediment = impedimentQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(toResponse(impediment));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }

  private static @Nullable String text(@Nullable SnowflakeId id) {
    return id == null ? null : Objects.requireNonNull(id.value()).toString();
  }

  private ImpedimentResponse toResponse(Impediment impediment) {
    return ImpedimentResponse.builder()
        .id(Objects.requireNonNull(text(impediment.getId())))
        .sprintId(Objects.requireNonNull(text(impediment.getSprintId())))
        .title(impediment.getTitle())
        .description(impediment.getDescription())
        .impact(impediment.getImpact())
        .assigneeId(text(impediment.getAssigneeId()))
        .status(impediment.getStatus())
        .resolvedAt(impediment.getResolvedAt())
        .createdAt(impediment.getCreatedAt())
        .updatedAt(impediment.getUpdatedAt())
        .build();
  }
}
