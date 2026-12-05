package undecided.association.relationshipMgmt.personRole.internal.command;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.personRole.internal.repository.EmployeeRepository;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeResigned;
import undecided.association.relationshipMgmt.personRole.spi.employees.SimpleEmployee;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.InvalidateSimpleEmployeeCommand;
import undecided.supporting.snowflake.SnowflakeId;

/** 従業員の無効化（退社処理）コマンドサービスです（UC-AS-PERSON-003）。 */
@RequiredArgsConstructor
@Service
public class InvalidateSimpleEmployeeCommandService implements InvalidateSimpleEmployeeCommand {
  private final EmployeeRepository employeeRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  /**
   * 従業員を無効化し、従業員退社完了イベント（EVT-AS-PERSON-003）を発行します。
   *
   * @param employeeId 無効化する従業員のID
   * @throws NotFoundBusinessException 従業員が存在しない場合
   * @throws IllegalStateException 従業員が既に無効の場合
   */
  @Override
  @Transactional
  public void invalidate(SnowflakeId employeeId) {
    SimpleEmployee employee =
        employeeRepository
            .findById(employeeId)
            .orElseThrow(
                () ->
                    new NotFoundBusinessException(
                        "Employee", "employeeId", String.valueOf(employeeId)));
    employee.invalidate();
    employeeRepository.save(employee);
    eventPublisher.publishEvent(new EmployeeResigned(employeeId, LocalDateTime.now(clock)));
  }
}
