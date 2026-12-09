package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.internal.ProductVisionRepository;
import undecided.agiloom.productDiscovery.internal.SuccessMetricRepository;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommandService;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標登録 API（POST /api/v1/success-metrics、UC-DIS-020、#855）と更新 API（PUT
 * /api/v1/success-metrics/{id}、UC-DIS-021、#856）の統合テストです。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("成功指標コマンドエンドポイントの統合テスト")
class SuccessMetricCommandEndpointMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private SuccessMetricRepository successMetricRepository;
  @Autowired private ProductGoalRepository productGoalRepository;
  @Autowired private ProductVisionRepository productVisionRepository;
  @Autowired private CreateProductVisionCommandService createProductVisionCommandService;
  @Autowired private CreateProductGoalCommandService createProductGoalCommandService;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;
  private SnowflakeId productVisionId;
  private SnowflakeId productGoalId;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    successMetricRepository.deleteAll();
    productVisionId =
        createProductVisionCommandService.execute(
            CreateProductVisionCommand.builder()
                .targetUsers("小規模開発チームのリーダー")
                .problem("要求の全体像が共有できず手戻りが多い")
                .futureVision("要求と実装が常につながっている開発")
                .build());
    productGoalId =
        createProductGoalCommandService.execute(
            CreateProductGoalCommand.builder()
                .productVisionId(productVisionId)
                .title("要求と実装のトレースを一元化する")
                .description("要求から実装までの対応関係を画面で追えるようにする")
                .startDate(LocalDate.of(2027, 1, 1))
                .endDate(LocalDate.of(2027, 3, 31))
                .build());
  }

  @AfterEach
  void tearDown() {
    // Product Goal・Product Vision を削除する他のテストが FK に阻まれないよう、作成したデータを片付ける
    successMetricRepository.deleteAll();
    productGoalRepository.deleteById(productGoalId);
    productVisionRepository.deleteById(productVisionId);
  }

  private Map<String, Object> validBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("productGoalId", productGoalId.toString());
    body.put("name", "週次アクティブユーザー数");
    body.put("definition", "1週間に1回以上ログインしたユーザーの数");
    body.put("unit", "人");
    body.put("baseline", 120.5);
    body.put("targetValue", 300);
    body.put("dataSource", "アクセスログ");
    body.put("updateFrequency", "WEEKLY");
    return body;
  }

  private MvcResult postSuccessMetric(Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/success-metrics")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  private void assertBadRequest(MvcResult result) {
    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(successMetricRepository.count()).isZero();
  }

  @Test
  @DisplayName("成功指標を登録したとき、200で登録内容が返り永続化される")
  void shouldRegisterSuccessMetric() throws Exception {
    MvcResult result = postSuccessMetric(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").isNull()).isFalse();
    assertThat(json.get("productGoalId").asText()).isEqualTo(productGoalId.toString());
    assertThat(json.get("name").asText()).isEqualTo("週次アクティブユーザー数");
    assertThat(json.get("definition").asText()).isEqualTo("1週間に1回以上ログインしたユーザーの数");
    assertThat(json.get("unit").asText()).isEqualTo("人");
    assertThat(json.get("baseline").decimalValue()).isEqualByComparingTo("120.5");
    assertThat(json.get("targetValue").decimalValue()).isEqualByComparingTo("300");
    assertThat(json.get("dataSource").asText()).isEqualTo("アクセスログ");
    assertThat(json.get("updateFrequency").asText()).isEqualTo("WEEKLY");
    assertThat(json.get("createdAt").isNull()).isFalse();
    assertThat(successMetricRepository.count()).isEqualTo(1L);
    SuccessMetric stored = successMetricRepository.findAll().get(0);
    assertThat(stored.getProductGoalId()).isEqualTo(productGoalId);
    assertThat(stored.getBaseline()).isEqualByComparingTo("120.5");
  }

  @Test
  @DisplayName("必須項目のみで登録したとき、200で任意項目はnullとなる")
  void shouldRegisterWithRequiredFieldsOnly() throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("productGoalId", productGoalId.toString());
    body.put("name", "週次アクティブユーザー数");
    body.put("definition", "1週間に1回以上ログインしたユーザーの数");

    MvcResult result = postSuccessMetric(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("baseline").isNull()).isTrue();
    assertThat(json.get("updateFrequency").isNull()).isTrue();
  }

  @Test
  @DisplayName("指標名が空のとき、400がProblem Detailsで返り登録されない")
  void shouldReturnBadRequestWhenNameIsBlank() throws Exception {
    Map<String, Object> body = validBody();
    body.put("name", "");

    assertBadRequest(postSuccessMetric(body));
  }

  @Test
  @DisplayName("定義が未入力のとき、400がProblem Detailsで返り登録されない")
  void shouldReturnBadRequestWhenDefinitionIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("definition");

    assertBadRequest(postSuccessMetric(body));
  }

  @Test
  @DisplayName("Product Goalが未指定のとき、400がProblem Detailsで返る")
  void shouldReturnBadRequestWhenProductGoalIdIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("productGoalId");

    assertBadRequest(postSuccessMetric(body));
  }

  @Test
  @DisplayName("指標名が100文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenNameTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("name", "あ".repeat(101));

    assertBadRequest(postSuccessMetric(body));
  }

  @Test
  @DisplayName("データ元が200文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenDataSourceTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("dataSource", "あ".repeat(201));

    assertBadRequest(postSuccessMetric(body));
  }

  @Test
  @DisplayName("基準値が数値でないとき、400が返る")
  void shouldReturnBadRequestWhenBaselineIsNotNumber() throws Exception {
    Map<String, Object> body = validBody();
    body.put("baseline", "百");

    assertBadRequest(postSuccessMetric(body));
  }

  @Test
  @DisplayName("目標値の小数部が4桁を超えるとき、400が返る")
  void shouldReturnBadRequestWhenTargetValueHasTooManyFractionDigits() throws Exception {
    Map<String, Object> body = validBody();
    body.put("targetValue", new BigDecimal("1.23456"));

    assertBadRequest(postSuccessMetric(body));
  }

  @Test
  @DisplayName("更新頻度がコード形式でないとき、400が返る")
  void shouldReturnBadRequestWhenUpdateFrequencyIsNotCode() throws Exception {
    Map<String, Object> body = validBody();
    body.put("updateFrequency", "週次");

    assertBadRequest(postSuccessMetric(body));
  }

  @Test
  @DisplayName("存在しないProduct Goalを指定したとき、404がProblem Detailsで返り登録されない")
  void shouldReturnNotFoundWhenProductGoalDoesNotExist() throws Exception {
    Map<String, Object> body = validBody();
    body.put("productGoalId", "999999");

    MvcResult result = postSuccessMetric(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(successMetricRepository.count()).isZero();
  }

  private String registerSuccessMetric() throws Exception {
    MvcResult result = postSuccessMetric(validBody());
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    return objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("id").asText();
  }

  private Map<String, Object> validUpdateBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("name", "月次アクティブユーザー数");
    body.put("definition", "1か月に1回以上ログインしたユーザーの数");
    body.put("unit", "名");
    body.put("baseline", 150.25);
    body.put("targetValue", 500);
    body.put("dataSource", "認証ログ");
    body.put("updateFrequency", "MONTHLY");
    return body;
  }

  private MvcResult putSuccessMetric(String id, Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            put("/api/v1/success-metrics/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  private void assertUpdateRejected(MvcResult result) {
    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    SuccessMetric stored = successMetricRepository.findAll().get(0);
    assertThat(stored.getName()).isEqualTo("週次アクティブユーザー数");
  }

  @Test
  @DisplayName("成功指標を更新したとき、200で更新内容が返り永続化される")
  void shouldUpdateSuccessMetric() throws Exception {
    String id = registerSuccessMetric();

    MvcResult result = putSuccessMetric(id, validUpdateBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").asText()).isEqualTo(id);
    assertThat(json.get("productGoalId").asText()).isEqualTo(productGoalId.toString());
    assertThat(json.get("name").asText()).isEqualTo("月次アクティブユーザー数");
    assertThat(json.get("definition").asText()).isEqualTo("1か月に1回以上ログインしたユーザーの数");
    assertThat(json.get("unit").asText()).isEqualTo("名");
    assertThat(json.get("baseline").decimalValue()).isEqualByComparingTo("150.25");
    assertThat(json.get("targetValue").decimalValue()).isEqualByComparingTo("500");
    assertThat(json.get("dataSource").asText()).isEqualTo("認証ログ");
    assertThat(json.get("updateFrequency").asText()).isEqualTo("MONTHLY");
    SuccessMetric stored = successMetricRepository.findAll().get(0);
    assertThat(stored.getName()).isEqualTo("月次アクティブユーザー数");
    assertThat(stored.getBaseline()).isEqualByComparingTo("150.25");
  }

  @Test
  @DisplayName("更新で指標名が空のとき、400がProblem Detailsで返り更新されない")
  void shouldReturnBadRequestWhenUpdateNameIsBlank() throws Exception {
    String id = registerSuccessMetric();
    Map<String, Object> body = validUpdateBody();
    body.put("name", "");

    assertUpdateRejected(putSuccessMetric(id, body));
  }

  @Test
  @DisplayName("更新で定義が未入力のとき、400がProblem Detailsで返り更新されない")
  void shouldReturnBadRequestWhenUpdateDefinitionIsMissing() throws Exception {
    String id = registerSuccessMetric();
    Map<String, Object> body = validUpdateBody();
    body.remove("definition");

    assertUpdateRejected(putSuccessMetric(id, body));
  }

  @Test
  @DisplayName("更新で指標名が100文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenUpdateNameTooLong() throws Exception {
    String id = registerSuccessMetric();
    Map<String, Object> body = validUpdateBody();
    body.put("name", "あ".repeat(101));

    assertUpdateRejected(putSuccessMetric(id, body));
  }

  @Test
  @DisplayName("更新で基準値が数値でないとき、400が返る")
  void shouldReturnBadRequestWhenUpdateBaselineIsNotNumber() throws Exception {
    String id = registerSuccessMetric();
    Map<String, Object> body = validUpdateBody();
    body.put("baseline", "百");

    assertUpdateRejected(putSuccessMetric(id, body));
  }

  @Test
  @DisplayName("更新で目標値の整数部が16桁を超えるとき、400が返る")
  void shouldReturnBadRequestWhenUpdateTargetValueHasTooManyIntegerDigits() throws Exception {
    String id = registerSuccessMetric();
    Map<String, Object> body = validUpdateBody();
    body.put("targetValue", new BigDecimal("10000000000000000"));

    assertUpdateRejected(putSuccessMetric(id, body));
  }

  @Test
  @DisplayName("更新で更新頻度がコード形式でないとき、400が返る")
  void shouldReturnBadRequestWhenUpdateUpdateFrequencyIsNotCode() throws Exception {
    String id = registerSuccessMetric();
    Map<String, Object> body = validUpdateBody();
    body.put("updateFrequency", "月次");

    assertUpdateRejected(putSuccessMetric(id, body));
  }

  @Test
  @DisplayName("存在しない成功指標を更新したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenSuccessMetricDoesNotExist() throws Exception {
    MvcResult result = putSuccessMetric("999999", validUpdateBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }
}
