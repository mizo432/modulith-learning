package undecided.association.relationshipMgmt.orgRole.internal.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationCommandApi} の単体テストです。PUT の委譲とステータスを検証します。 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("OrganizationCommandApiの単体テスト")
class OrganizationCommandApiTest {

  @Mock private OrganizationCommand organizationCommand;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.standaloneSetup(new OrganizationCommandApi(organizationCommand)).build();
  }

  @Test
  @DisplayName("PUTで204を返し、コマンドへ委譲すること")
  void shouldDelegateToCommandAndReturnNoContent() throws Exception {
    String body =
        """
        {
          "organizationId": 1,
          "partyId": 2,
          "organizationCode": "ORG001",
          "name": "新名称",
          "organizationTypeCode": "DEPARTMENT",
          "parentOrganizationId": null,
          "status": "ACTIVE",
          "validFrom": "2026-01-01T00:00:00",
          "validTo": null
        }
        """;

    mockMvc
        .perform(put("/api/organizations/1").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isNoContent());

    ArgumentCaptor<Organization> captor = ArgumentCaptor.forClass(Organization.class);
    verify(organizationCommand).update(org.mockito.ArgumentMatchers.eq(SnowflakeId.of(1L)), captor.capture());
    assertThat(captor.getValue().getName()).isEqualTo("新名称");
  }

  @Test
  @DisplayName("POST /{id}/deactivateで204を返し、コマンドへ委譲すること")
  void shouldDelegateDeactivateToCommandAndReturnNoContent() throws Exception {
    mockMvc.perform(post("/api/organizations/1/deactivate")).andExpect(status().isNoContent());

    verify(organizationCommand).deactivate(SnowflakeId.of(1L));
  }

  @Test
  @DisplayName("PATCH /{id}/parentで204を返し、コマンドへ委譲すること")
  void shouldDelegateChangeParentToCommandAndReturnNoContent() throws Exception {
    mockMvc
        .perform(
            patch("/api/organizations/1/parent")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentOrganizationId\": 2}"))
        .andExpect(status().isNoContent());

    verify(organizationCommand).changeParent(SnowflakeId.of(1L), SnowflakeId.of(2L));
  }

  @Test
  @DisplayName("PATCH /{id}/parentで親にnullを指定でき、コマンドへ委譲すること")
  void shouldDelegateChangeParentWithNullParent() throws Exception {
    mockMvc
        .perform(
            patch("/api/organizations/1/parent")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentOrganizationId\": null}"))
        .andExpect(status().isNoContent());

    verify(organizationCommand).changeParent(SnowflakeId.of(1L), null);
  }
}
