package undecided.association.relationshipMgmt.personRole.spi.employees.dto;

import org.jspecify.annotations.NonNull;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeNo;
import undecided.association.relationshipMgmt.personRole.spi.employees.FullName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SearchName;
import undecided.association.relationshipMgmt.spi.party.contact.EmailAddress;
import undecided.association.relationshipMgmt.spi.party.contact.PhoneNo;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.supporting.snowflake.SnowflakeId;

public record EmployeeDto(
    @NonNull SnowflakeId employeeId,
    @NonNull EmployeeNo employeeNo,
    @NonNull SearchName searchName,
    @NonNull FullName fullName,
    @NonNull Person person,
    @NonNull EmailAddress emailAddress,
    @NonNull PhoneNo phoneNo) {}
