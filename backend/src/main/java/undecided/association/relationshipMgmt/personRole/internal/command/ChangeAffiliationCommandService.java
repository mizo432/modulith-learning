package undecided.association.relationshipMgmt.personRole.internal.command;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.personRole.internal.repository.AffiliationRepository;
import undecided.association.relationshipMgmt.personRole.internal.repository.EmployeeRepository;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.association.relationshipMgmt.personRole.spi.OrganizationAvailability;
import undecided.association.relationshipMgmt.personRole.spi.employees.SimpleEmployee;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.ChangeAffiliationCommand;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** 所属組織の変更コマンドサービスです（UC-AS-PERSON-007）。 */
@RequiredArgsConstructor
@Service
class ChangeAffiliationCommandService implements ChangeAffiliationCommand {
  private final EmployeeRepository employeeRepository;
  private final AffiliationRepository affiliationRepository;
  private final OrganizationAvailability organizationAvailability;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final Clock clock;

  /**
   * 現在の主所属を有効開始日で終了し、新しい主所属を作成します。
   *
   * @throws IllegalArgumentException 有効開始日が過去日の場合、または変更後の組織が有効でない場合（RL-AS-PERSON-06）
   * @throws NotFoundBusinessException 従業員が存在しない場合
   * @throws IllegalStateException 従業員が退社済み（無効）の場合、または現在の主所属を有効開始日で終了できない場合
   */
  @Override
  @Transactional
  public SnowflakeId change(
      SnowflakeId employeeId,
      SnowflakeId organizationId,
      @Nullable String position,
      LocalDate validFrom) {
    LocalDateTime now = LocalDateTime.now(clock);
    if (validFrom.isBefore(now.toLocalDate())) {
      throw new IllegalArgumentException("validFrom must not be in the past: " + validFrom);
    }
    SimpleEmployee employee =
        employeeRepository
            .findById(employeeId)
            .orElseThrow(
                () ->
                    new NotFoundBusinessException(
                        "Employee", "employeeId", String.valueOf(employeeId)));
    if (!employee.isActive()) {
      throw new IllegalStateException("Employee is inactive: " + employeeId);
    }
    if (!organizationAvailability.isActive(organizationId)) {
      throw new IllegalArgumentException("Organization is not active: " + organizationId);
    }

    LocalDateTime startAt = validFrom.atStartOfDay();
    for (Affiliation current : affiliationRepository.findByEmployeeIdAndIsPrimaryTrue(employeeId)) {
      if (current.isEffectiveAt(now)) {
        current.closeAt(startAt);
        affiliationRepository.save(current);
      }
    }
    Affiliation created =
        Affiliation.startPrimary(
            snowflakeIdGenerator.nextIdValue(), employeeId, organizationId, position, startAt);
    affiliationRepository.save(created);
    return created.getAffiliationId();
  }
}
