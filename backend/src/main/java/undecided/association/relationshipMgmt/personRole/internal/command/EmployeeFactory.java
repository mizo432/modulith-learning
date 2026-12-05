package undecided.association.relationshipMgmt.personRole.internal.command;

import undecided.association.relationshipMgmt.personRole.spi.employees.SimpleEmployee;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.EmployeeDto;

public interface EmployeeFactory {

  SimpleEmployee create(EmployeeDto employeeDto);
}
