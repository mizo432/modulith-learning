package undecided.association.relationshipMgmt.orgRole.internal.store;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.association.relationshipMgmt.orgRole.spi.Store;
import undecided.association.relationshipMgmt.orgRole.spi.StoreQuery;
import undecided.supporting.snowflake.SnowflakeId;

@ExtendWith(MockitoExtension.class)
class StoreQueryApiTest {

  @Mock private StoreQuery query;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.standaloneSetup(new StoreQueryApi(query)).build();
  }

  private Store store(long id, String name, long companyId) {
    return new Store(
        SnowflakeId.of(id),
        name,
        SnowflakeId.of(companyId),
        null,
        null,
        "ACTIVE",
        LocalDateTime.of(2026, 1, 1, 0, 0));
  }

  @Test
  void getWithoutCompanyCodeReturnsAllStores() throws Exception {
    when(query.findAll()).thenReturn(List.of(store(1L, "店舗A", 101L)));

    mockMvc
        .perform(get("/api/stores"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].name").value("店舗A"));
  }

  @Test
  void getWithCompanyCodeReturnsFilteredStores() throws Exception {
    when(query.findByCompanyCode("ORG-Q-101")).thenReturn(List.of(store(1L, "店舗A", 101L)));

    mockMvc
        .perform(get("/api/stores").param("companyCode", "ORG-Q-101"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].name").value("店舗A"));
  }
}
