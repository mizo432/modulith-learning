package undecided.supporting.databaseDef.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;

/**
 * データベース定義 API の統合テスト（#237 UC-01 / #238 UC-02）。
 *
 * <p>{@code GET /do/databases} と {@code GET /do/databases/{databaseName}} の応答と、
 * 存在しないデータベース名に対するエラー応答を検証します。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("データベース定義API")
class DatabaseDefinitionApiMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  private String currentDatabase() {
    return jdbcTemplate.queryForObject("SELECT current_database()", String.class);
  }

  @Test
  @DisplayName("GET /do/databases を呼んだとき、200で接続中のデータベースを含む一覧が返る")
  void getDatabasesReturnsList() throws Exception {
    MvcResult result =
        mockMvc
            .perform(get("/do/databases"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andReturn();

    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    assertThat(body.isArray()).isTrue();
    boolean containsCurrent = false;
    for (JsonNode node : body) {
      if (currentDatabase().equals(node.get("databaseName").asText())) {
        containsCurrent = true;
      }
    }
    assertThat(containsCurrent).isTrue();
  }

  @Test
  @DisplayName("GET /do/databases/{databaseName} を呼んだとき、200でスキーマ一覧が返る")
  void getSchemasReturnsList() throws Exception {
    MvcResult result =
        mockMvc
            .perform(get("/do/databases/{databaseName}", currentDatabase()))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andReturn();

    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    assertThat(body.isArray()).isTrue();
    boolean containsPublic = false;
    for (JsonNode node : body) {
      if ("public".equals(node.get("schemaName").asText())) {
        containsPublic = true;
      }
    }
    assertThat(containsPublic).isTrue();
  }

  @Test
  @DisplayName("GET /do/databases/{存在しないデータベース名} を呼んだとき、エラーレスポンスが返る")
  void getSchemasWithUnknownDatabaseReturnsError() throws Exception {
    mockMvc
        .perform(get("/do/databases/{databaseName}", "no_such_database_xyz"))
        .andExpect(status().isInternalServerError())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
  }
}
