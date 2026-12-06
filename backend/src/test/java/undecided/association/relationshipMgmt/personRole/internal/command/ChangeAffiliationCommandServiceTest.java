package undecided.association.relationshipMgmt.personRole.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.personRole.internal.repository.AffiliationRepository;
import undecided.association.relationshipMgmt.personRole.internal.repository.EmployeeRepository;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.association.relationshipMgmt.personRole.spi.OrganizationAvailability;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeNo;
import undecided.association.relationshipMgmt.personRole.spi.employees.FullName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SearchName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SimpleEmployee;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** {@link ChangeAffiliationCommandService} の単体テストです（UC-AS-PERSON-007）。 */
@Tag("small")
@DisplayName("ChangeAffiliationCommandServiceの単体テスト")
@ExtendWith(MockitoExtension.class)
class ChangeAffiliationCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  // 2026-12-06 10:00（Asia/Tokyo）
  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-06T01:00:00Z"), ZONE);
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);
  private static final SnowflakeId EMPLOYEE_ID = SnowflakeId.of(4000000001L);
  private static final SnowflakeId OLD_ORGANIZATION_ID = SnowflakeId.of(100L);
  private static final SnowflakeId NEW_ORGANIZATION_ID = SnowflakeId.of(200L);
  private static final SnowflakeId NEW_AFFILIATION_ID = SnowflakeId.of(9000000001L);

  @Mock private EmployeeRepository employeeRepository;
  @Mock private AffiliationRepository affiliationRepository;
  @Mock private OrganizationAvailability organizationAvailability;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  private ChangeAffiliationCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new ChangeAffiliationCommandService(
            employeeRepository,
            affiliationRepository,
            organizationAvailability,
            snowflakeIdGenerator,
            CLOCK);
  }

  private SimpleEmployee activeEmployee() {
    return SimpleEmployee.create(
        EMPLOYEE_ID,
        EmployeeNo.of("1234567890"),
        SearchName.of("田中太郎"),
        FullName.of("田中太郎"),
        null);
  }

  private Affiliation currentPrimary() {
    return Affiliation.startPrimary(
        SnowflakeId.of(1L),
        EMPLOYEE_ID,
        OLD_ORGANIZATION_ID,
        "一般",
        LocalDateTime.of(2026, 4, 1, 0, 0));
  }

  private void givenValidEmployeeAndOrganization() {
    when(employeeRepository.findById(EMPLOYEE_ID)).thenReturn(Optional.of(activeEmployee()));
    when(organizationAvailability.isActive(NEW_ORGANIZATION_ID)).thenReturn(true);
  }

  @Test
  @DisplayName("現在の主所属を新しい有効開始日で閉じ、新しい主所属を作成すること")
  void shouldCloseCurrentPrimaryAndStartNewPrimary() {
    givenValidEmployeeAndOrganization();
    Affiliation current = currentPrimary();
    when(affiliationRepository.findByEmployeeIdAndIsPrimaryTrue(EMPLOYEE_ID))
        .thenReturn(List.of(current));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_AFFILIATION_ID);
    LocalDate validFrom = TODAY.plusDays(10);

    SnowflakeId result = service.change(EMPLOYEE_ID, NEW_ORGANIZATION_ID, "課長", validFrom);

    assertThat(result).isEqualTo(NEW_AFFILIATION_ID);
    assertThat(current.getValidTo()).isEqualTo(validFrom.atStartOfDay());
    ArgumentCaptor<Affiliation> saved = ArgumentCaptor.forClass(Affiliation.class);
    verify(affiliationRepository, times(2)).save(saved.capture());
    assertThat(saved.getAllValues()).first().isSameAs(current);
    Affiliation created = saved.getAllValues().get(1);
    assertThat(created.getAffiliationId()).isEqualTo(NEW_AFFILIATION_ID);
    assertThat(created.getEmployeeId()).isEqualTo(EMPLOYEE_ID);
    assertThat(created.getOrganizationId()).isEqualTo(NEW_ORGANIZATION_ID);
    assertThat(created.getPosition()).isEqualTo("課長");
    assertThat(created.isPrimary()).isTrue();
    assertThat(created.getValidFrom()).isEqualTo(validFrom.atStartOfDay());
    assertThat(created.getValidTo()).isNull();
  }

  @Test
  @DisplayName("有効開始日が今日の場合は受け付けること")
  void shouldAcceptToday() {
    givenValidEmployeeAndOrganization();
    when(affiliationRepository.findByEmployeeIdAndIsPrimaryTrue(EMPLOYEE_ID)).thenReturn(List.of());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_AFFILIATION_ID);

    SnowflakeId result = service.change(EMPLOYEE_ID, NEW_ORGANIZATION_ID, null, TODAY);

    assertThat(result).isEqualTo(NEW_AFFILIATION_ID);
  }

  @Test
  @DisplayName("現在の主所属が無い場合は新しい主所属の作成のみ行うこと")
  void shouldOnlyStartNewPrimaryWhenNoCurrentPrimary() {
    givenValidEmployeeAndOrganization();
    when(affiliationRepository.findByEmployeeIdAndIsPrimaryTrue(EMPLOYEE_ID)).thenReturn(List.of());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_AFFILIATION_ID);

    service.change(EMPLOYEE_ID, NEW_ORGANIZATION_ID, null, TODAY.plusDays(1));

    ArgumentCaptor<Affiliation> saved = ArgumentCaptor.forClass(Affiliation.class);
    verify(affiliationRepository).save(saved.capture());
    assertThat(saved.getValue().getAffiliationId()).isEqualTo(NEW_AFFILIATION_ID);
    assertThat(saved.getValue().getPosition()).isNull();
  }

  @Test
  @DisplayName("既に終了している主所属は閉じ直さないこと")
  void shouldNotCloseEndedPrimary() {
    givenValidEmployeeAndOrganization();
    Affiliation ended = currentPrimary();
    LocalDateTime endedAt = LocalDateTime.of(2026, 10, 1, 0, 0);
    ended.closeAt(endedAt);
    when(affiliationRepository.findByEmployeeIdAndIsPrimaryTrue(EMPLOYEE_ID))
        .thenReturn(List.of(ended));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_AFFILIATION_ID);

    service.change(EMPLOYEE_ID, NEW_ORGANIZATION_ID, null, TODAY.plusDays(1));

    assertThat(ended.getValidTo()).isEqualTo(endedAt);
    ArgumentCaptor<Affiliation> saved = ArgumentCaptor.forClass(Affiliation.class);
    verify(affiliationRepository).save(saved.capture());
    assertThat(saved.getValue().getAffiliationId()).isEqualTo(NEW_AFFILIATION_ID);
  }

  @Test
  @DisplayName("有効開始日が過去日の場合はIllegalArgumentExceptionになり、何も保存しないこと")
  void shouldRejectPastValidFrom() {
    assertThatThrownBy(
            () -> service.change(EMPLOYEE_ID, NEW_ORGANIZATION_ID, null, TODAY.minusDays(1)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(affiliationRepository, never()).save(any());
  }

  @Test
  @DisplayName("従業員が存在しない場合はNotFoundBusinessExceptionになること")
  void shouldThrowNotFoundWhenEmployeeMissing() {
    when(employeeRepository.findById(EMPLOYEE_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.change(EMPLOYEE_ID, NEW_ORGANIZATION_ID, null, TODAY))
        .isInstanceOf(NotFoundBusinessException.class);
    verify(affiliationRepository, never()).save(any());
  }

  @Test
  @DisplayName("退社済み（無効）の従業員はIllegalStateExceptionになること")
  void shouldRejectInactiveEmployee() {
    SimpleEmployee employee = activeEmployee();
    employee.invalidate();
    when(employeeRepository.findById(EMPLOYEE_ID)).thenReturn(Optional.of(employee));

    assertThatThrownBy(() -> service.change(EMPLOYEE_ID, NEW_ORGANIZATION_ID, null, TODAY))
        .isInstanceOf(IllegalStateException.class);
    verify(affiliationRepository, never()).save(any());
  }

  @Test
  @DisplayName("変更後の組織が有効でない場合はIllegalArgumentExceptionになること（RL-AS-PERSON-06）")
  void shouldRejectInactiveOrganization() {
    when(employeeRepository.findById(EMPLOYEE_ID)).thenReturn(Optional.of(activeEmployee()));
    when(organizationAvailability.isActive(NEW_ORGANIZATION_ID)).thenReturn(false);

    assertThatThrownBy(() -> service.change(EMPLOYEE_ID, NEW_ORGANIZATION_ID, null, TODAY))
        .isInstanceOf(IllegalArgumentException.class);
    verify(affiliationRepository, never()).save(any());
  }
}
