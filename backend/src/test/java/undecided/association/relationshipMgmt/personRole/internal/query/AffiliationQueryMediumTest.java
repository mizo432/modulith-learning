package undecided.association.relationshipMgmt.personRole.internal.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.personRole.internal.repository.AffiliationRepository;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.association.relationshipMgmt.personRole.spi.AffiliationQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link AffiliationQuery} の Medium テストです。 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class AffiliationQueryMediumTest {

  @Autowired private AffiliationQuery affiliationQuery;

  @Autowired private AffiliationRepository affiliationRepository;

  @BeforeEach
  void setUp() {
    affiliationRepository.deleteAll();
  }

  private Affiliation affiliation(long id, long employeeId, long organizationId) {
    return new Affiliation(
        SnowflakeId.of(id),
        SnowflakeId.of(employeeId),
        SnowflakeId.of(organizationId),
        "一般",
        true,
        LocalDateTime.of(2026, 4, 1, 0, 0),
        LocalDateTime.of(2027, 3, 31, 23, 59));
  }

  @Test
  @DisplayName("指定した組織の所属だけが返ること")
  void shouldReturnAffiliationsOfOrganization() {
    affiliationRepository.save(affiliation(1L, 10L, 100L));
    affiliationRepository.save(affiliation(2L, 11L, 100L));
    affiliationRepository.save(affiliation(3L, 12L, 200L));

    List<Affiliation> result = affiliationQuery.findByOrganizationId(SnowflakeId.of(100L));

    assertThat(result).hasSize(2);
    assertThat(result)
        .extracting(Affiliation::getEmployeeId)
        .containsExactlyInAnyOrder(SnowflakeId.of(10L), SnowflakeId.of(11L));
  }

  @Test
  @DisplayName("所属が無い組織は空リストが返ること")
  void shouldReturnEmptyForOrganizationWithoutAffiliations() {
    List<Affiliation> result = affiliationQuery.findByOrganizationId(SnowflakeId.of(999L));

    assertThat(result).isEmpty();
  }

  @Test
  @DisplayName("従業員の主所属の履歴が終了済みを含み新しい順に返ること")
  void shouldReturnEmployeeHistoryNewestFirst() {
    SnowflakeId employeeId = SnowflakeId.of(10L);
    affiliationRepository.save(
        new Affiliation(
            SnowflakeId.of(11L),
            employeeId,
            SnowflakeId.of(100L),
            "一般",
            true,
            LocalDateTime.of(2024, 4, 1, 0, 0),
            LocalDateTime.of(2025, 3, 31, 23, 59)));
    affiliationRepository.save(
        new Affiliation(
            SnowflakeId.of(12L),
            employeeId,
            SnowflakeId.of(200L),
            "課長",
            true,
            LocalDateTime.of(2025, 4, 1, 0, 0),
            LocalDateTime.of(2026, 3, 31, 23, 59)));
    affiliationRepository.save(
        Affiliation.startPrimary(
            SnowflakeId.of(13L),
            employeeId,
            SnowflakeId.of(300L),
            "部長",
            LocalDateTime.of(2026, 4, 1, 0, 0)));
    // 主所属でない所属は履歴に含めない
    affiliationRepository.save(
        new Affiliation(
            SnowflakeId.of(14L),
            employeeId,
            SnowflakeId.of(400L),
            "兼務",
            false,
            LocalDateTime.of(2026, 4, 1, 0, 0),
            LocalDateTime.of(2027, 3, 31, 23, 59)));
    // 他の従業員の所属は含めない
    affiliationRepository.save(affiliation(15L, 99L, 100L));

    List<Affiliation> result = affiliationQuery.findHistoryByEmployeeId(employeeId);

    assertThat(result)
        .extracting(Affiliation::getAffiliationId)
        .containsExactly(SnowflakeId.of(13L), SnowflakeId.of(12L), SnowflakeId.of(11L));
  }

  @Test
  @DisplayName("従業員の所属一覧が主所属・兼務・終了済みを含めて返ること")
  void shouldReturnAllAffiliationsOfEmployee() {
    SnowflakeId employeeId = SnowflakeId.of(10L);
    // 主所属（現行）
    affiliationRepository.save(affiliation(21L, 10L, 100L));
    // 兼務（主所属でない所属）
    affiliationRepository.save(
        new Affiliation(
            SnowflakeId.of(22L),
            employeeId,
            SnowflakeId.of(200L),
            "兼務",
            false,
            LocalDateTime.of(2026, 4, 1, 0, 0),
            LocalDateTime.of(2027, 3, 31, 23, 59)));
    // 終了済みの主所属
    affiliationRepository.save(
        new Affiliation(
            SnowflakeId.of(23L),
            employeeId,
            SnowflakeId.of(300L),
            "一般",
            true,
            LocalDateTime.of(2024, 4, 1, 0, 0),
            LocalDateTime.of(2025, 3, 31, 23, 59)));
    // 他の従業員の所属は含めない
    affiliationRepository.save(affiliation(24L, 99L, 100L));

    List<Affiliation> result = affiliationQuery.findByEmployeeId(employeeId);

    assertThat(result)
        .extracting(Affiliation::getAffiliationId)
        .containsExactlyInAnyOrder(SnowflakeId.of(21L), SnowflakeId.of(22L), SnowflakeId.of(23L));
  }

  @Test
  @DisplayName("所属が無い従業員は空リストが返ること")
  void shouldReturnEmptyForEmployeeWithoutAffiliations() {
    List<Affiliation> result = affiliationQuery.findByEmployeeId(SnowflakeId.of(999L));

    assertThat(result).isEmpty();
  }

  @Test
  @DisplayName("所属履歴が無い従業員は空リストが返ること")
  void shouldReturnEmptyForEmployeeWithoutHistory() {
    List<Affiliation> result = affiliationQuery.findHistoryByEmployeeId(SnowflakeId.of(999L));

    assertThat(result).isEmpty();
  }
}
