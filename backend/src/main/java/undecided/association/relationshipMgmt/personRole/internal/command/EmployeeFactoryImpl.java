package undecided.association.relationshipMgmt.personRole.internal.command;

import org.springframework.stereotype.Component;
import undecided.association.relationshipMgmt.personRole.spi.employees.SimpleEmployee;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.EmployeeDto;

/** 従業員エンティティのファクトリ実装クラスです。 EmployeeDtoからSimpleEmployeeエンティティへの変換を行います。 */
@Component
public class EmployeeFactoryImpl implements EmployeeFactory {

  /**
   * EmployeeDtoからSimpleEmployeeエンティティを作成します。
   *
   * @param employeeDto 従業員情報のDTO。employeeId、employeeNo、searchName、fullName、person、emailAddress、phoneNoを含みます。
   * @return 作成されたSimpleEmployeeエンティティ。
   */
  @Override
  public SimpleEmployee create(EmployeeDto employeeDto) {
    return SimpleEmployee.create(
        employeeDto.employeeId(),
        employeeDto.employeeNo(),
        employeeDto.searchName(),
        employeeDto.fullName(),
        employeeDto.person().getPartyId());
  }
}
