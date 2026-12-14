package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標の更新系API（UC-AD-010 成功指標を定義する）。 */
@RestController
class ReleaseSuccessMetricCommandController {

  private final DefineReleaseSuccessMetricCommandService defineReleaseSuccessMetricCommandService;
  private final ReleaseSuccessMetricQueryService releaseSuccessMetricQueryService;

  ReleaseSuccessMetricCommandController(
      DefineReleaseSuccessMetricCommandService defineReleaseSuccessMetricCommandService,
      ReleaseSuccessMetricQueryService releaseSuccessMetricQueryService) {
    this.defineReleaseSuccessMetricCommandService = defineReleaseSuccessMetricCommandService;
    this.releaseSuccessMetricQueryService = releaseSuccessMetricQueryService;
  }

  /**
   * リリース計画に成功指標を定義し、201 で定義済の成功指標を返す。計画と成功指標は多対1のため、計画の下の複数形のパスにする。
   * AG-01 の成功指標の API（/api/v1/success-metrics）とは別のパスにする。目標値は Bean Validation で整数であることを確かめた後に
   * {@code longValueExact} で変換するため、丸めは起きない。
   */
  @PostMapping("/api/v1/release-plans/{releasePlanId}/success-metrics")
  public ResponseEntity<ReleaseSuccessMetricResponse> defineSuccessMetric(
      @PathVariable String releasePlanId,
      @Valid @RequestBody DefineReleaseSuccessMetricRequest request) {
    DefineReleaseSuccessMetricCommand command =
        new DefineReleaseSuccessMetricCommand(
            RequestIds.of(releasePlanId),
            Objects.requireNonNull(request.getName()),
            Objects.requireNonNull(request.getTargetValue()).longValueExact(),
            Objects.requireNonNull(request.getMeasurementMethod()),
            Objects.requireNonNull(request.getMeasurementFrequency()),
            Objects.requireNonNull(request.getUnit()),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = defineReleaseSuccessMetricCommandService.execute(command);
    ReleaseSuccessMetric metric = releaseSuccessMetricQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ReleaseSuccessMetricResponse.from(metric));
  }
}
