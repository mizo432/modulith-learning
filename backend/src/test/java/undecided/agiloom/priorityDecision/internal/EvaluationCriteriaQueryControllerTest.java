package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準参照API（GET /api/v1/products/{productId}/evaluation-criteria）のテスト（UC-PR-003 評価基準を参照する）。
 *
 * <p>例外の変換は PriorityDecisionExceptionHandler が担う。ハンドラは対象のコントローラーを {@code assignableTypes} で限定しているため、
 * 新しいクエリ用コントローラーが対象に含まれていなければ 404・400 の確認は失敗する。操作者を指定せずに参照できること（役割で
 * 判定しないこと、UC 関連アクター ACT-01・ACT-02・ACT-05、制約1「全ユーザーが参照できる」）も、要求に操作者を含めずに確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("EvaluationCriteriaQueryControllerのテスト（UC-PR-003 評価基準を参照する）")
class EvaluationCriteriaQueryControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId DEFINED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9101L);
  private static final String REMARKS = "四半期ごとに見直す";
  private static final LocalDateTime DEFINED_AT = LocalDateTime.of(2026, 12, 16, 10, 30);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 20, 15, 45);

  @Mock private EvaluationCriteriaQueryService evaluationCriteriaQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new EvaluationCriteriaQueryController(evaluationCriteriaQueryService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
  }

  private MvcResult get(String productId) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/products/" + productId + "/evaluation-criteria"))
        .andReturn();
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    String json = result.getResponse().getContentAsString();
    Map<String, Object> body = JsonPath.read(json, "$");
    assertThat(body).containsKeys("title", "status", "detail");
    assertThat(body).doesNotContainKeys("trace", "stackTrace", "exception");
    assertThat(json).doesNotContain("at undecided.").doesNotContain("java.lang.");
  }

  private static EvaluationCriterionItem item(
      long id, EvaluationCategory category, String name, String weight) {
    return EvaluationCriterionItem.define(
        SnowflakeId.of(id), category, name, new BigDecimal(weight));
  }

  /**
   * 定義後に更新した評価基準（定義日時と更新日時が異なる、備考あり）。評価項目は入力の順を確かめるため、カテゴリの宣言順と異なる順
   * （コスト・価値・リスク・Kano）にする。
   */
  private static EvaluationCriteria updatedCriteria() {
    EvaluationCriteria criteria =
        EvaluationCriteria.define(
            CRITERIA_ID,
            PRODUCT_ID,
            List.of(
                item(9201L, EvaluationCategory.VALUE, "顧客価値", "40"),
                item(9202L, EvaluationCategory.KANO, "Kano分類", "20"),
                item(9203L, EvaluationCategory.RISK, "技術リスク", "25"),
                item(9204L, EvaluationCategory.COST, "開発コスト", "15")),
            REMARKS,
            DEFINED_BY,
            DEFINED_AT);
    criteria.update(
        List.of(
            item(9301L, EvaluationCategory.COST, "開発コスト", "40"),
            item(9302L, EvaluationCategory.VALUE, "顧客価値", "30"),
            item(9303L, EvaluationCategory.RISK, "技術リスク", "10"),
            item(9304L, EvaluationCategory.KANO, "Kano分類", "20")),
        UPDATED_AT);
    return criteria;
  }

  @Test
  @DisplayName("評価基準が定義されているとき、200でINF-PR-01の全項目を返す（IDは文字列、状態はコード値、評価項目は入力の順、定義者・定義日時・更新日時・備考）（基本フロー3）")
  void shouldReturnCriteria() throws Exception {
    when(evaluationCriteriaQueryService.getByProductId(PRODUCT_ID)).thenReturn(updatedCriteria());

    MvcResult result = get(String.valueOf(PRODUCT_ID.value()));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
    assertThat(JsonPath.<Object>read(json, "$.productId")).isEqualTo("1001");
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEFINED");
    assertThat(JsonPath.<Object>read(json, "$.remarks")).isEqualTo(REMARKS);
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-16T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-20T15:45:00");
    assertThat(JsonPath.<List<String>>read(json, "$.items[*].category"))
        .containsExactly("COST", "VALUE", "RISK", "KANO");
    assertThat(JsonPath.<List<String>>read(json, "$.items[*].name"))
        .containsExactly("開発コスト", "顧客価値", "技術リスク", "Kano分類");
    assertThat(JsonPath.<List<Number>>read(json, "$.items[*].weight"))
        .extracting(weight -> new BigDecimal(weight.toString()))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("40"), new BigDecimal("30"), new BigDecimal("10"), new BigDecimal("20"));
  }

  @Test
  @DisplayName("操作者を指定しない要求で、パスのプロダクトIDをそのままサービスへ渡して参照できる（ACT-01・ACT-02・ACT-05、制約1 全ユーザーが参照できる）")
  void shouldPassPathProductIdWithoutActor() throws Exception {
    when(evaluationCriteriaQueryService.getByProductId(PRODUCT_ID)).thenReturn(updatedCriteria());

    MvcResult result = get(String.valueOf(PRODUCT_ID.value()));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    verify(evaluationCriteriaQueryService).getByProductId(PRODUCT_ID);
  }

  @Test
  @DisplayName("プロダクトに評価基準が定義されていないとき（EntityNotFoundException）、404（RFC 9457）となり、サービスのメッセージをdetailに返す（代替フロー3a）")
  void shouldReturnNotFound() throws Exception {
    String message = "Evaluation criteria not found: product 1001";
    when(evaluationCriteriaQueryService.getByProductId(PRODUCT_ID))
        .thenThrow(new EntityNotFoundException(message));

    MvcResult result = get(String.valueOf(PRODUCT_ID.value()));

    assertProblem(result, 404);
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(message);
  }

  @Test
  @DisplayName("プロダクトIDが数値でないとき、400（RFC 9457）となり、サービスを呼ばない")
  void shouldRejectNonNumericProductId() throws Exception {
    MvcResult result = get("abc");

    assertProblem(result, 400);
    verifyNoInteractions(evaluationCriteriaQueryService);
  }
}
