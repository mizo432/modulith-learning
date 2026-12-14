package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 利用状況の参照系API（UC-AD-009 基本フロー5 ユーザーが内容を確認する）。 */
@RestController
class UsageQueryController {

  private final UsageQueryService usageQueryService;

  UsageQueryController(UsageQueryService usageQueryService) {
    this.usageQueryService = usageQueryService;
  }

  /** 利用状況の一覧を返す。利用状況がなければ空の配列を返す。 */
  @GetMapping("/api/v1/usages")
  public ResponseEntity<List<UsageResponse>> listUsages() {
    return ResponseEntity.ok(usageQueryService.findAll().stream().map(UsageResponse::from).toList());
  }

  /** 利用状況を返す。存在しなければ 404。 */
  @GetMapping("/api/v1/usages/{usageId}")
  public ResponseEntity<UsageResponse> getUsage(@PathVariable String usageId) {
    return ResponseEntity.ok(UsageResponse.from(usageQueryService.getById(RequestIds.of(usageId))));
  }
}
