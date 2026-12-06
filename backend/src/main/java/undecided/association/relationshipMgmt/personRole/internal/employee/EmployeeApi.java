package undecided.association.relationshipMgmt.personRole.internal.employee;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.association.relationshipMgmt.personRole.spi.AffiliationQuery;
import undecided.association.relationshipMgmt.personRole.spi.employees.Employee;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
@RequestMapping("/api/employees")
public class EmployeeApi {

  private final Clock clock;

  private final AffiliationQuery affiliationQuery;

  public EmployeeApi(Clock clock, AffiliationQuery affiliationQuery) {
    this.clock = clock;
    this.affiliationQuery = affiliationQuery;
  }

  @GetMapping
  Employee get() {
    return Employee.create(SnowflakeId.of(1L), "", "", LocalDateTime.now(clock), null);
  }

  /**
   * 指定した従業員の部署変更履歴を取得します（UC-AS-PERSON-008）。
   *
   * @param employeeId 対象従業員のID
   * @return 部署変更履歴（履歴が無い場合は空リスト）
   */
  @GetMapping("/{employeeId}/affiliation-history")
  List<Affiliation> getAffiliationHistory(@PathVariable SnowflakeId employeeId) {
    return affiliationQuery.findHistoryByEmployeeId(employeeId);
  }

  /**
   * 指定した従業員の所属組織一覧を取得します（UC-AS-PERSON-009）。
   *
   * @param employeeId 対象従業員のID
   * @return 所属組織一覧（所属が無い場合は空リスト）
   */
  @GetMapping("/{employeeId}/affiliations")
  List<Affiliation> getAffiliations(@PathVariable SnowflakeId employeeId) {
    return affiliationQuery.findByEmployeeId(employeeId);
  }
}
