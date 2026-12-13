package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/** リリース計画の参照系API（UC-AD-001 作成した計画の照会、UC-AD-003 リリースを参照する）。 */
@RestController
class ReleasePlanQueryController {

  private final ReleasePlanQueryService releasePlanQueryService;

  ReleasePlanQueryController(ReleasePlanQueryService releasePlanQueryService) {
    this.releasePlanQueryService = releasePlanQueryService;
  }

  /** リリース計画の一覧を返す（UC-AD-003 基本フロー2）。計画がなければ空の配列を返す。 */
  @GetMapping("/api/v1/release-plans")
  public ResponseEntity<List<ReleasePlanResponse>> listReleasePlans() {
    return ResponseEntity.ok(
        releasePlanQueryService.findAll().stream().map(ReleasePlanResponse::from).toList());
  }

  /** ID でリリース計画を返す。存在しなければ 404。 */
  @GetMapping("/api/v1/release-plans/{releasePlanId}")
  public ResponseEntity<ReleasePlanResponse> getReleasePlan(@PathVariable String releasePlanId) {
    SnowflakeId id = RequestIds.of(releasePlanId);
    return ResponseEntity.ok(
        ReleasePlanResponse.from(requireReleasePlan(releasePlanQueryService.findById(id), id)));
  }

  /** 照会結果を返す。リリース計画が存在しない場合は 404 とする。 */
  private static ReleasePlan requireReleasePlan(Optional<ReleasePlan> found, SnowflakeId id) {
    return found.orElseThrow(
        () -> new EntityNotFoundException("Release plan not found: " + id.value()));
  }
}
