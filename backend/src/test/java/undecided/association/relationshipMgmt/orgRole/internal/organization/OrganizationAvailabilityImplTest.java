package undecided.association.relationshipMgmt.orgRole.internal.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationAvailabilityImpl} の単体テストです（RL-AS-PERSON-06）。 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("OrganizationAvailabilityImplの単体テスト")
class OrganizationAvailabilityImplTest {

  private static final SnowflakeId ORGANIZATION_ID = SnowflakeId.of(100L);

  @Mock private OrganizationQuery organizationQuery;

  private OrganizationAvailabilityImpl availability;

  @BeforeEach
  void setUp() {
    availability = new OrganizationAvailabilityImpl(organizationQuery);
  }

  private Organization organization(String status) {
    return new Organization(
        ORGANIZATION_ID,
        SnowflakeId.of(200L),
        "ORG100",
        "営業部",
        "DEPARTMENT",
        null,
        status,
        LocalDateTime.of(2026, 1, 1, 0, 0));
  }

  @Test
  @DisplayName("有効な組織はtrueを返すこと")
  void shouldReturnTrueForActiveOrganization() {
    when(organizationQuery.findById(ORGANIZATION_ID))
        .thenReturn(Optional.of(organization("ACTIVE")));

    assertThat(availability.isActive(ORGANIZATION_ID)).isTrue();
  }

  @Test
  @DisplayName("廃止された組織はfalseを返すこと")
  void shouldReturnFalseForInactiveOrganization() {
    when(organizationQuery.findById(ORGANIZATION_ID))
        .thenReturn(Optional.of(organization("INACTIVE")));

    assertThat(availability.isActive(ORGANIZATION_ID)).isFalse();
  }

  @Test
  @DisplayName("存在しない組織はfalseを返すこと")
  void shouldReturnFalseForMissingOrganization() {
    when(organizationQuery.findById(ORGANIZATION_ID)).thenReturn(Optional.empty());

    assertThat(availability.isActive(ORGANIZATION_ID)).isFalse();
  }
}
