package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.supporting.snowflake.SnowflakeId;

/** リリース計画の参照系API（UC-AD-001 作成した計画の照会）。 */
@RestController
class ReleasePlanQueryController {

  private final ReleasePlanQueryService releasePlanQueryService;

  ReleasePlanQueryController(ReleasePlanQueryService releasePlanQueryService) {
    this.releasePlanQueryService = releasePlanQueryService;
  }

  /** ID でリリース計画を返す。存在しなければ 404。 */
  @GetMapping("/api/v1/release-plans/{releasePlanId}")
  public ResponseEntity<ReleasePlanResponse> getReleasePlan(@PathVariable String releasePlanId) {
    SnowflakeId id = RequestIds.of(releasePlanId);
    return ResponseEntity.ok(
        ReleasePlanResponse.from(
            releasePlanQueryService
                .findById(id)
                .orElseThrow(
                    () -> new EntityNotFoundException("Release plan not found: " + id.value()))));
  }
}
