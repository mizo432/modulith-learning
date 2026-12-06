package undecided.association.relationshipMgmt.personRole.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.personRole.internal.repository.AffiliationRepository;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link AffiliationQueryService} のテストクラスです。 */
@ExtendWith(MockitoExtension.class)
class AffiliationQueryServiceTest {

  @Mock private AffiliationRepository affiliationRepository;

  @InjectMocks private AffiliationQueryService affiliationQueryService;

  @Test
  @DisplayName("組織IDによる所属一覧の取得をリポジトリへ委譲すること")
  void shouldDelegateFindByOrganizationId() {
    SnowflakeId organizationId = SnowflakeId.of(100L);
    Affiliation affiliation =
        new Affiliation(
            SnowflakeId.of(1L),
            SnowflakeId.of(10L),
            organizationId,
            "課長",
            true,
            LocalDateTime.of(2026, 4, 1, 0, 0),
            LocalDateTime.of(2027, 3, 31, 23, 59));
    when(affiliationRepository.findByOrganizationId(organizationId))
        .thenReturn(List.of(affiliation));

    List<Affiliation> result = affiliationQueryService.findByOrganizationId(organizationId);

    assertThat(result).containsExactly(affiliation);
    verify(affiliationRepository).findByOrganizationId(organizationId);
  }

  @Test
  @DisplayName("従業員の所属履歴が有効開始日時の新しい順に返ること")
  void shouldReturnHistoryNewestFirst() {
    SnowflakeId employeeId = SnowflakeId.of(10L);
    Affiliation oldest =
        new Affiliation(
            SnowflakeId.of(1L),
            employeeId,
            SnowflakeId.of(100L),
            "一般",
            true,
            LocalDateTime.of(2024, 4, 1, 0, 0),
            LocalDateTime.of(2025, 3, 31, 23, 59));
    Affiliation middle =
        new Affiliation(
            SnowflakeId.of(2L),
            employeeId,
            SnowflakeId.of(200L),
            "課長",
            true,
            LocalDateTime.of(2025, 4, 1, 0, 0),
            LocalDateTime.of(2026, 3, 31, 23, 59));
    Affiliation newest =
        Affiliation.startPrimary(
            SnowflakeId.of(3L),
            employeeId,
            SnowflakeId.of(300L),
            "部長",
            LocalDateTime.of(2026, 4, 1, 0, 0));
    when(affiliationRepository.findByEmployeeIdAndIsPrimaryTrue(employeeId))
        .thenReturn(List.of(oldest, newest, middle));

    List<Affiliation> result = affiliationQueryService.findHistoryByEmployeeId(employeeId);

    assertThat(result).containsExactly(newest, middle, oldest);
    verify(affiliationRepository).findByEmployeeIdAndIsPrimaryTrue(employeeId);
  }

  @Test
  @DisplayName("従業員IDによる所属一覧の取得をリポジトリへ委譲すること")
  void shouldDelegateFindByEmployeeId() {
    SnowflakeId employeeId = SnowflakeId.of(10L);
    Affiliation primary =
        new Affiliation(
            SnowflakeId.of(1L),
            employeeId,
            SnowflakeId.of(100L),
            "課長",
            true,
            LocalDateTime.of(2026, 4, 1, 0, 0),
            LocalDateTime.of(2027, 3, 31, 23, 59));
    Affiliation secondary =
        new Affiliation(
            SnowflakeId.of(2L),
            employeeId,
            SnowflakeId.of(200L),
            "兼務",
            false,
            LocalDateTime.of(2026, 4, 1, 0, 0),
            LocalDateTime.of(2027, 3, 31, 23, 59));
    when(affiliationRepository.findByEmployeeId(employeeId))
        .thenReturn(List.of(primary, secondary));

    List<Affiliation> result = affiliationQueryService.findByEmployeeId(employeeId);

    assertThat(result).containsExactly(primary, secondary);
    verify(affiliationRepository).findByEmployeeId(employeeId);
  }

  @Test
  @DisplayName("所属履歴が無い従業員は空リストが返ること")
  void shouldReturnEmptyHistory() {
    SnowflakeId employeeId = SnowflakeId.of(999L);
    when(affiliationRepository.findByEmployeeIdAndIsPrimaryTrue(employeeId))
        .thenReturn(List.of());

    List<Affiliation> result = affiliationQueryService.findHistoryByEmployeeId(employeeId);

    assertThat(result).isEmpty();
  }
}
