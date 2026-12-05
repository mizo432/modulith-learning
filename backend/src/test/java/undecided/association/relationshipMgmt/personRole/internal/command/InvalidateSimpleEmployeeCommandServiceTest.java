package undecided.association.relationshipMgmt.personRole.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.association.relationshipMgmt.personRole.internal.repository.EmployeeRepository;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeNo;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeResigned;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeStatus;
import undecided.association.relationshipMgmt.personRole.spi.employees.FullName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SearchName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SimpleEmployee;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link InvalidateSimpleEmployeeCommandService} の単体テストです（UC-AS-PERSON-003）。 */
@Tag("small")
@DisplayName("InvalidateSimpleEmployeeCommandServiceの単体テスト")
@ExtendWith(MockitoExtension.class)
class InvalidateSimpleEmployeeCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-06T01:00:00Z"), ZONE);
  private static final SnowflakeId EMPLOYEE_ID = SnowflakeId.of(4000000001L);

  @Mock private EmployeeRepository employeeRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private InvalidateSimpleEmployeeCommandService service;

  @BeforeEach
  void setUp() {
    service = new InvalidateSimpleEmployeeCommandService(employeeRepository, eventPublisher, CLOCK);
  }

  private SimpleEmployee activeEmployee() {
    return SimpleEmployee.create(
        EMPLOYEE_ID,
        EmployeeNo.of("1234567890"),
        SearchName.of("田中太郎"),
        FullName.of("田中太郎"),
        null);
  }

  @Test
  @DisplayName("有効な従業員を無効化して保存し、Clockの時刻で退社完了イベントを発行すること")
  void shouldInvalidateSaveAndPublishEvent() {
    SimpleEmployee employee = activeEmployee();
    when(employeeRepository.findById(EMPLOYEE_ID)).thenReturn(Optional.of(employee));

    service.invalidate(EMPLOYEE_ID);

    ArgumentCaptor<SimpleEmployee> saved = ArgumentCaptor.forClass(SimpleEmployee.class);
    verify(employeeRepository).save(saved.capture());
    assertThat(saved.getValue().getStatus()).isEqualTo(EmployeeStatus.INACTIVE);

    ArgumentCaptor<EmployeeResigned> event = ArgumentCaptor.forClass(EmployeeResigned.class);
    verify(eventPublisher).publishEvent(event.capture());
    assertThat(event.getValue().employeeId()).isEqualTo(EMPLOYEE_ID);
    assertThat(event.getValue().resignedAt()).isEqualTo(LocalDateTime.of(2026, 12, 6, 10, 0));
  }

  @Test
  @DisplayName("対象の従業員が存在しない場合はNotFoundBusinessExceptionになること")
  void shouldThrowNotFoundWhenEmployeeMissing() {
    when(employeeRepository.findById(EMPLOYEE_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.invalidate(EMPLOYEE_ID))
        .isInstanceOf(NotFoundBusinessException.class);
    verify(employeeRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any(Object.class));
  }

  @Test
  @DisplayName("既に無効な従業員はIllegalStateExceptionになり、保存もイベント発行もしないこと")
  void shouldRejectAlreadyInactiveEmployee() {
    SimpleEmployee employee = activeEmployee();
    employee.invalidate();
    when(employeeRepository.findById(EMPLOYEE_ID)).thenReturn(Optional.of(employee));

    assertThatThrownBy(() -> service.invalidate(EMPLOYEE_ID))
        .isInstanceOf(IllegalStateException.class);
    verify(employeeRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any(Object.class));
  }
}
