package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.DefineDependencyCommand;
import undecided.agiloom.sprintExecution.internal.command.DefineDependencyCommandService;
import undecided.agiloom.sprintExecution.internal.query.DependencyQueryService;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.supporting.snowflake.SnowflakeId;

/** 依存関係のコマンド系API（UC-SP-012 依存関係を定義する、SCR-015 Sprint Board）。 */
@RestController
public class DependencyCommandController {

  private final DefineDependencyCommandService defineDependencyCommandService;
  private final DependencyQueryService dependencyQueryService;

  public DependencyCommandController(
      DefineDependencyCommandService defineDependencyCommandService,
      DependencyQueryService dependencyQueryService) {
    this.defineDependencyCommandService = defineDependencyCommandService;
    this.dependencyQueryService = dependencyQueryService;
  }

  /** 選択した Sprint Backlog項目（依存元）に依存関係を定義する。 */
  @PostMapping("/api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/dependencies")
  public ResponseEntity<DependencyResponse> defineDependency(
      @PathVariable String sprintId,
      @PathVariable String sprintBacklogItemId,
      @Valid @RequestBody DefineDependencyRequest request) {
    DefineDependencyCommand command =
        DefineDependencyCommand.builder()
            .sprintId(RequestIds.of(sprintId))
            .sourceItemId(RequestIds.of(sprintBacklogItemId))
            .targetItemId(RequestIds.of(Objects.requireNonNull(request.getTargetItemId())))
            .dependencyType(request.getDependencyType())
            .description(request.getDescription())
            .actorEmployeeId(RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = defineDependencyCommandService.execute(command);
    Dependency dependency = dependencyQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(DependencyResponse.from(dependency));
  }
}
