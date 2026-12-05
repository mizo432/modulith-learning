package undecided.association.relationshipMgmt.personRole.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.personRole.internal.repository.EmployeeRepository;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeNo;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeStatus;
import undecided.association.relationshipMgmt.personRole.spi.employees.FullName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SearchName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SimpleEmployee;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link InvalidateSimpleEmployeeCommandService} の統合テストです（UC-AS-PERSON-003）。 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("InvalidateSimpleEmployeeCommandServiceの統合テスト")
class InvalidateSimpleEmployeeCommandServiceMediumTest {

  private static final SnowflakeId EMPLOYEE_ID = SnowflakeId.of(4000000801L);

  @Autowired private InvalidateSimpleEmployeeCommandService service;

  @Autowired private EmployeeRepository employeeRepository;

  @BeforeEach
  void setUp() {
    employeeRepository.deleteAll();
    employeeRepository.save(
        SimpleEmployee.create(
            EMPLOYEE_ID,
            EmployeeNo.of("0000000801"),
            SearchName.of("田中太郎"),
            FullName.of("田中太郎"),
            null));
  }

  @Test
  @DisplayName("無効化した従業員の状態がINACTIVEとして永続化されること")
  void shouldPersistInactiveStatus() {
    service.invalidate(EMPLOYEE_ID);

    SimpleEmployee reloaded = employeeRepository.findById(EMPLOYEE_ID).orElseThrow();
    assertThat(reloaded.getStatus()).isEqualTo(EmployeeStatus.INACTIVE);
  }

  @Test
  @DisplayName("既に無効な従業員の無効化は拒否され、状態はINACTIVEのままであること")
  void shouldRejectAlreadyInactiveEmployee() {
    service.invalidate(EMPLOYEE_ID);

    assertThatThrownBy(() -> service.invalidate(EMPLOYEE_ID))
        .isInstanceOf(IllegalStateException.class);
    assertThat(employeeRepository.findById(EMPLOYEE_ID).orElseThrow().getStatus())
        .isEqualTo(EmployeeStatus.INACTIVE);
  }
}
