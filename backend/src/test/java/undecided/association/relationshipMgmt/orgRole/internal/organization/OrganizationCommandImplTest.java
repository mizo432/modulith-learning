package undecided.association.relationshipMgmt.orgRole.internal.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationCommandImpl} の単体テストです。UC-AS-ORG-002 の更新ルールを検証します。 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("OrganizationCommandImplの単体テスト")
class OrganizationCommandImplTest {

  private static final SnowflakeId ORGANIZATION_ID = SnowflakeId.of(1L);
  private static final LocalDateTime VALID_FROM = LocalDateTime.of(2026, 1, 1, 0, 0);

  @Mock private OrganizationRepository organizationRepository;

  @InjectMocks private OrganizationCommandImpl organizationCommand;

  private Organization organization(String name, String status) {
    return new Organization(
        ORGANIZATION_ID,
        SnowflakeId.of(2L),
        "ORG001",
        name,
        "DEPARTMENT",
        null,
        status,
        VALID_FROM);
  }

  @Nested
  @DisplayName("updateメソッドのテスト")
  class UpdateMethodTest {

    @Test
    @DisplayName("存在する組織を更新して保存すること")
    void shouldUpdateAndSaveExistingOrganization() {
      when(organizationRepository.findById(ORGANIZATION_ID))
          .thenReturn(Optional.of(organization("旧名称", "ACTIVE")));

      organizationCommand.update(ORGANIZATION_ID, organization("新名称", "ACTIVE"));

      ArgumentCaptor<Organization> captor = ArgumentCaptor.forClass(Organization.class);
      verify(organizationRepository).save(captor.capture());
      assertThat(captor.getValue().getName()).isEqualTo("新名称");
      assertThat(captor.getValue().getOrganizationId()).isEqualTo(ORGANIZATION_ID);
    }

    @Test
    @DisplayName("存在しない組織はEntityNotFoundExceptionになること")
    void shouldThrowEntityNotFoundWhenOrganizationDoesNotExist() {
      when(organizationRepository.findById(ORGANIZATION_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(
              () -> organizationCommand.update(ORGANIZATION_ID, organization("新名称", "ACTIVE")))
          .isInstanceOf(EntityNotFoundException.class);
      verify(organizationRepository, never()).save(any());
    }

    @Test
    @DisplayName("INACTIVEの組織は更新できず保存しないこと（RL-AS-ORG-08）")
    void shouldRejectUpdateOfInactiveOrganization() {
      when(organizationRepository.findById(ORGANIZATION_ID))
          .thenReturn(Optional.of(organization("廃止済み組織", "INACTIVE")));

      assertThatThrownBy(
              () -> organizationCommand.update(ORGANIZATION_ID, organization("新名称", "ACTIVE")))
          .isInstanceOf(IllegalStateException.class);
      verify(organizationRepository, never()).save(any());
    }
  }

  @Nested
  @DisplayName("deactivateメソッドのテスト")
  class DeactivateMethodTest {

    @Test
    @DisplayName("存在する組織を無効化して保存すること")
    void shouldDeactivateAndSaveExistingOrganization() {
      when(organizationRepository.findById(ORGANIZATION_ID))
          .thenReturn(Optional.of(organization("対象組織", "ACTIVE")));

      organizationCommand.deactivate(ORGANIZATION_ID);

      ArgumentCaptor<Organization> captor = ArgumentCaptor.forClass(Organization.class);
      verify(organizationRepository).save(captor.capture());
      assertThat(captor.getValue().getStatus()).isEqualTo("INACTIVE");
    }

    @Test
    @DisplayName("存在しない組織はEntityNotFoundExceptionになること")
    void shouldThrowEntityNotFoundWhenOrganizationDoesNotExist() {
      when(organizationRepository.findById(ORGANIZATION_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> organizationCommand.deactivate(ORGANIZATION_ID))
          .isInstanceOf(EntityNotFoundException.class);
      verify(organizationRepository, never()).save(any());
    }

    @Test
    @DisplayName("既にINACTIVEの組織は無効化できず保存しないこと")
    void shouldRejectDeactivateOfInactiveOrganization() {
      when(organizationRepository.findById(ORGANIZATION_ID))
          .thenReturn(Optional.of(organization("廃止済み組織", "INACTIVE")));

      assertThatThrownBy(() -> organizationCommand.deactivate(ORGANIZATION_ID))
          .isInstanceOf(IllegalStateException.class);
      verify(organizationRepository, never()).save(any());
    }
  }
}
