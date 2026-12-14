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
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標（INF-AD-05）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class ReleaseSuccessMetricCommandController {

  private final DefineReleaseSuccessMetricCommandService defineReleaseSuccessMetricCommandService;
  private final UpdateReleaseSuccessMetricCommandService updateReleaseSuccessMetricCommandService;
  private final ReleaseSuccessMetricQueryService releaseSuccessMetricQueryService;

  ReleaseSuccessMetricCommandController(
      DefineReleaseSuccessMetricCommandService defineReleaseSuccessMetricCommandService,
      UpdateReleaseSuccessMetricCommandService updateReleaseSuccessMetricCommandService,
      ReleaseSuccessMetricQueryService releaseSuccessMetricQueryService) {
    this.defineReleaseSuccessMetricCommandService = defineReleaseSuccessMetricCommandService;
    this.updateReleaseSuccessMetricCommandService = updateReleaseSuccessMetricCommandService;
    this.releaseSuccessMetricQueryService = releaseSuccessMetricQueryService;
  }

  /**
   * リリース計画に成功指標を定義し、201 で定義済の成功指標を返す（UC-AD-010）。計画と成功指標は多対1のため、計画の下の複数形の
   * パスにする。AG-01 の成功指標の API（/api/v1/success-metrics）とは別のパスにする。目標値は Bean Validation で整数であることを
   * 確かめた後に {@code longValueExact} で変換するため、丸めは起きない。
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
    return ResponseEntity.status(HttpStatus.CREATED).body(responseOf(id));
  }

  /**
   * リリース計画に属する成功指標の目標値・測定方法・測定頻度を置き換え、200 で更新後の成功指標を返す（UC-AD-011）。定義と同じ
   * 計画の下のパスに指標の ID を付ける。目標値の変換は定義と同じく丸めを起こさない。
   */
  @PutMapping("/api/v1/release-plans/{releasePlanId}/success-metrics/{successMetricId}")
  public ResponseEntity<ReleaseSuccessMetricResponse> updateSuccessMetric(
      @PathVariable String releasePlanId,
      @PathVariable String successMetricId,
      @Valid @RequestBody UpdateReleaseSuccessMetricRequest request) {
    UpdateReleaseSuccessMetricCommand command =
        new UpdateReleaseSuccessMetricCommand(
            RequestIds.of(releasePlanId),
            RequestIds.of(successMetricId),
            Objects.requireNonNull(request.getTargetValue()).longValueExact(),
            Objects.requireNonNull(request.getMeasurementMethod()),
            Objects.requireNonNull(request.getMeasurementFrequency()),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = updateReleaseSuccessMetricCommandService.execute(command);
    return ResponseEntity.ok(responseOf(id));
  }

  /** 保存した成功指標を ID で読み直し、応答に変換する。 */
  private ReleaseSuccessMetricResponse responseOf(SnowflakeId id) {
    ReleaseSuccessMetric metric = releaseSuccessMetricQueryService.findById(id).orElseThrow();
    return ReleaseSuccessMetricResponse.from(metric);
  }
}
