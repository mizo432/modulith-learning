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
}
