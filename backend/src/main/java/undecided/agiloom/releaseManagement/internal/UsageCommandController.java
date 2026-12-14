package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.supporting.snowflake.SnowflakeId;

/** 利用状況の更新系API（UC-AD-009 利用状況を確認する）。 */
@RestController
class UsageCommandController {

  private final CheckUsageCommandService checkUsageCommandService;
  private final UsageQueryService usageQueryService;

  UsageCommandController(
      CheckUsageCommandService checkUsageCommandService, UsageQueryService usageQueryService) {
    this.checkUsageCommandService = checkUsageCommandService;
    this.usageQueryService = usageQueryService;
  }

  /** ES-07 から利用状況を取得して登録し、201 で登録した利用状況を返す（基本フロー2〜5）。 */
  @PostMapping("/api/v1/usages")
  public ResponseEntity<UsageResponse> checkUsage(@Valid @RequestBody CheckUsageRequest request) {
    CheckUsageCommand command =
        new CheckUsageCommand(
            Objects.requireNonNull(request.getFeatureName()),
            Objects.requireNonNull(request.getPeriodStart()),
            Objects.requireNonNull(request.getPeriodEnd()));

    SnowflakeId id = checkUsageCommandService.check(command);
    Usage usage = usageQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED).body(UsageResponse.from(usage));
  }
}
