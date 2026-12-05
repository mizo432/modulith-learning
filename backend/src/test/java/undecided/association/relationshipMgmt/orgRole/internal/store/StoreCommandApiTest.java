package undecided.association.relationshipMgmt.orgRole.internal.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import undecided.association.relationshipMgmt.orgRole.spi.Store;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("StoreCommandApiの単体テスト")
class StoreCommandApiTest {

  @Mock private StoreCommand storeCommand;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.standaloneSetup(new StoreCommandApi(storeCommand)).build();
  }

  @Test
  @DisplayName("POSTで201を返し、コマンドへ委譲すること")
  void shouldDelegateInsertToCommandAndReturnCreated() throws Exception {
    String body =
        """
        {
          "storeId": 1,
          "name": "店舗A",
          "companyId": 10,
          "address": "東京都千代田区",
          "phoneNumber": "03-0000-0000",
          "status": "ACTIVE",
          "validFrom": "2026-04-01T00:00:00"
        }
        """;

    mockMvc
        .perform(post("/api/stores").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", "http://localhost/api/stores/1"));

    ArgumentCaptor<Store> captor = ArgumentCaptor.forClass(Store.class);
    verify(storeCommand).insert(captor.capture());
    assertThat(captor.getValue().getName()).isEqualTo("店舗A");
  }
}
