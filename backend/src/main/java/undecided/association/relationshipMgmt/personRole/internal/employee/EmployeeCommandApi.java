package undecided.association.relationshipMgmt.personRole.internal.employee;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.InvalidateSimpleEmployeeCommand;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員の変更（Command）を担当するREST APIコントローラーです。
 *
 * <p>CQRSパターンに従い、書き込み操作のみを担当します。
 */
@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeCommandApi {

  private final InvalidateSimpleEmployeeCommand invalidateCommand;

  /**
   * 従業員を無効化（退社処理）します（UC-AS-PERSON-003）。
   *
   * @param employeeId 無効化対象の従業員ID（文字列で受け取りSnowflakeIdに変換）
   * @return 204 No Contentレスポンス
   */
  @PostMapping("/{employeeId}/invalidate")
  ResponseEntity<Void> invalidate(@PathVariable("employeeId") String employeeId) {
    invalidateCommand.invalidate(SnowflakeId.of(Long.parseLong(employeeId)));
    return ResponseEntity.noContent().build();
  }
}
