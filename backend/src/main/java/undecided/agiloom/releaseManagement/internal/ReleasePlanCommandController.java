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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/** リリース計画の更新系API（UC-AD-001 リリースを計画する、UC-AD-002 リリースを更新する）。 */
@RestController
class ReleasePlanCommandController {

  private final PlanReleaseCommandService planReleaseCommandService;
  private final UpdateReleaseCommandService updateReleaseCommandService;
  private final ReleasePlanQueryService releasePlanQueryService;

  ReleasePlanCommandController(
      PlanReleaseCommandService planReleaseCommandService,
      UpdateReleaseCommandService updateReleaseCommandService,
      ReleasePlanQueryService releasePlanQueryService) {
    this.planReleaseCommandService = planReleaseCommandService;
    this.updateReleaseCommandService = updateReleaseCommandService;
    this.releasePlanQueryService = releasePlanQueryService;
  }

  /** 対象プロダクトのリリースを計画し、201 で計画中のリリース計画を返す。 */
  @PostMapping("/api/v1/products/{productId}/release-plans")
  public ResponseEntity<ReleasePlanResponse> planRelease(
      @PathVariable String productId, @Valid @RequestBody PlanReleaseRequest request) {
    PlanReleaseCommand command =
        new PlanReleaseCommand(
            RequestIds.of(productId),
            Objects.requireNonNull(request.getName()),
            Objects.requireNonNull(request.getTargetVersion()),
            Objects.requireNonNull(request.getPlannedDate()),
            request.getDependencies(),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = planReleaseCommandService.execute(command);
    ReleasePlan plan = releasePlanQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED).body(ReleasePlanResponse.from(plan));
  }

  /** リリース計画のリリース対象・計画日付・依存関係を更新し、200 で更新後のリリース計画を返す。 */
  @PutMapping("/api/v1/release-plans/{releasePlanId}")
  public ResponseEntity<ReleasePlanResponse> updateRelease(
      @PathVariable String releasePlanId, @Valid @RequestBody UpdateReleaseRequest request) {
    UpdateReleaseCommand command =
        new UpdateReleaseCommand(
            RequestIds.of(releasePlanId),
            Objects.requireNonNull(request.getName()),
            Objects.requireNonNull(request.getTargetVersion()),
            Objects.requireNonNull(request.getPlannedDate()),
            request.getDependencies(),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = updateReleaseCommandService.execute(command);
    ReleasePlan plan = releasePlanQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(ReleasePlanResponse.from(plan));
  }
}
