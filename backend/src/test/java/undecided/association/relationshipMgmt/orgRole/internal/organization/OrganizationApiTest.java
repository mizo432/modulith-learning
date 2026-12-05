package undecided.association.relationshipMgmt.orgRole.internal.organization;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistory;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistoryQuery;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationQuery;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.association.relationshipMgmt.personRole.spi.AffiliationQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationApi} の単体テストです。組織変更履歴の取得を検証します。 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("OrganizationApiの単体テスト")
class OrganizationApiTest {

  @Mock private OrganizationQuery organizationQuery;

  @Mock private OrganizationChangeHistoryQuery historyQuery;

  @Mock private AffiliationQuery affiliationQuery;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
            new OrganizationApi(organizationQuery, historyQuery, affiliationQuery))
            .build();
  }

  private OrganizationChangeHistory history() {
    return new OrganizationChangeHistory(
        SnowflakeId.of(10L),
        SnowflakeId.of(1L),
        "組織A",
        OrganizationChangeHistory.CHANGE_TYPE_UPDATE,
        LocalDateTime.of(2026, 12, 5, 19, 30),
        null,
        "組織情報を更新しました");
  }

  @Test
  @DisplayName("条件なしで変更履歴を取得できること")
  void shouldGetHistoryWithoutConditions() throws Exception {
    when(historyQuery.search(null, null, null, null)).thenReturn(List.of(history()));

    mockMvc.perform(get("/api/organizations/history")).andExpect(status().isOk());

    verify(historyQuery).search(null, null, null, null);
  }

  @Test
  @DisplayName("組織IDと変更タイプを条件に変更履歴を取得できること")
  void shouldGetHistoryWithConditions() throws Exception {
    when(historyQuery.search(SnowflakeId.of(5L), "UPDATE", null, null))
        .thenReturn(List.of(history()));

    mockMvc
        .perform(get("/api/organizations/history").param("organizationId", "5").param("changeType", "UPDATE"))
        .andExpect(status().isOk());

    verify(historyQuery).search(SnowflakeId.of(5L), "UPDATE", null, null);
  }

  @Test
  @DisplayName("組織の所属従業員一覧を取得すること")
  void shouldFindMembersByOrganizationId() throws Exception {
    Affiliation affiliation =
        new Affiliation(
            SnowflakeId.of(1L),
            SnowflakeId.of(10L),
            SnowflakeId.of(5L),
            "課長",
            true,
            LocalDateTime.of(2026, 4, 1, 0, 0),
            LocalDateTime.of(2027, 3, 31, 23, 59));
    when(affiliationQuery.findByOrganizationId(SnowflakeId.of(5L)))
        .thenReturn(List.of(affiliation));

    mockMvc.perform(get("/api/organizations/5/employees")).andExpect(status().isOk());

    verify(affiliationQuery).findByOrganizationId(SnowflakeId.of(5L));
  }
}
