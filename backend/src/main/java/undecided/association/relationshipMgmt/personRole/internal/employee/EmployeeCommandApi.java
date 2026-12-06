package undecided.association.relationshipMgmt.personRole.internal.employee;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.ChangeAffiliationCommand;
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

  private final ChangeAffiliationCommand changeAffiliationCommand;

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

  /**
   * 従業員の所属組織を変更します（UC-AS-PERSON-007）。
   *
   * @param employeeId 対象の従業員ID（文字列で受け取りSnowflakeIdに変換）
   * @param request 所属変更リクエスト
   * @return 201 Createdレスポンス（作成した所属IDを文字列で返す）
   */
  @PostMapping("/{employeeId}/affiliation-changes")
  ResponseEntity<AffiliationChangeResponse> changeAffiliation(
      @PathVariable("employeeId") String employeeId,
      @RequestBody AffiliationChangeRequest request) {
    SnowflakeId affiliationId =
        changeAffiliationCommand.change(
            SnowflakeId.of(Long.parseLong(employeeId)),
            SnowflakeId.of(Long.parseLong(request.organizationId())),
            request.position(),
            request.validFrom());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(new AffiliationChangeResponse(String.valueOf(affiliationId.value())));
  }

  /**
   * 所属変更リクエストです。
   *
   * @param organizationId 変更後の組織ID（文字列。部署も組織として扱う）
   * @param position 変更後の役職（任意）
   * @param validFrom 変更の有効開始日（過去日は不可）
   */
  record AffiliationChangeRequest(
      String organizationId, @Nullable String position, LocalDate validFrom) {}

  /**
   * 所属変更レスポンスです。
   *
   * @param affiliationId 作成した所属のID（文字列）
   */
  record AffiliationChangeResponse(String affiliationId) {}
}
