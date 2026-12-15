package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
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
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.agiloom.releaseManagement.spi.FeedbackStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバックの参照系API（UC-AD-016 フィードバックを参照する）のテスト。
 *
 * <p>例外ハンドラ（{@link ReleasePlanExceptionHandler}）を組み込み、404・400 が RFC 9457（Problem Details）になることを確かめる。
 * 例外ハンドラは対象のコントローラーを限定しているため、新しいコントローラーが対象に含まれていなければこのテストは失敗する。
 * 操作者を指定せずに参照できること（役割で絞り込まないこと、UC-AD-016 関連アクター・制約1）も、要求に操作者を含めずに確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleaseFeedbackQueryControllerのテスト（UC-AD-016 フィードバックを参照する）")
class ReleaseFeedbackQueryControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(9002L);
  private static final SnowflakeId WITHOUT_CODES_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId WITH_CODES_ID = SnowflakeId.of(9602L);

  private static final LocalDateTime WITHOUT_CODES_CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime WITH_CODES_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 30);

  @Mock private ReleaseFeedbackQueryService releaseFeedbackQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new ReleaseFeedbackQueryController(releaseFeedbackQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** 分類・重要度が未入力のフィードバック（計画 A）。 */
  private static Feedback withoutCodes() {
    return Feedback.collect(
        WITHOUT_CODES_ID,
        PLAN_A_ID,
        "佐藤 一郎",
        "通知が多すぎる",
        null,
        null,
        WITHOUT_CODES_CREATED_AT);
  }

  /** 分類・重要度を入力したフィードバック（計画 B）。 */
  private static Feedback withCodes() {
    return Feedback.collect(
        WITH_CODES_ID,
        PLAN_B_ID,
        "山田 花子",
        "検索結果の並び順を保存できるようにしてほしい",
        "FEATURE_REQUEST",
        "HIGH",
        WITH_CODES_CREATED_AT);
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static void assertProblem(MvcResult result, int status, String title)
      throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.title"))
        .isEqualTo(title);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、操作者を指定しなくても200で、サービスが返したフィードバックをその順のまま返す")
  void shouldListFeedbacksInServiceOrder() throws Exception {
    // サービスが返す順と ID の大小を揃えず、コントローラが並べ替えたり計画で絞ったりしないことを確かめる
    when(releaseFeedbackQueryService.findAll()).thenReturn(List.of(withCodes(), withoutCodes()));

    MvcResult result = get("/api/v1/release-feedbacks");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$[*].id")).containsExactly("9602", "9601");
    assertThat(JsonPath.<List<Object>>read(json, "$[*].releasePlanId"))
        .containsExactly("9002", "9001");
  }

  @Test
  @DisplayName("一覧の各要素は、フィードバックの全属性と計画のIDを持ち（IDは文字列）、未入力の分類・重要度は null で返す")
  void shouldListAllAttributesOfEachFeedback() throws Exception {
    when(releaseFeedbackQueryService.findAll()).thenReturn(List.of(withCodes(), withoutCodes()));

    MvcResult result = get("/api/v1/release-feedbacks");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$[0].id")).isEqualTo("9602");
    assertThat(JsonPath.<Object>read(json, "$[0].releasePlanId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$[0].userName")).isEqualTo("山田 花子");
    assertThat(JsonPath.<Object>read(json, "$[0].content"))
        .isEqualTo("検索結果の並び順を保存できるようにしてほしい");
    assertThat(JsonPath.<Object>read(json, "$[0].category")).isEqualTo("FEATURE_REQUEST");
    assertThat(JsonPath.<Object>read(json, "$[0].importance")).isEqualTo("HIGH");
    assertThat(JsonPath.<Object>read(json, "$[0].status")).isEqualTo(FeedbackStatus.NEW.name());
    assertThat(JsonPath.<Object>read(json, "$[0].createdAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$[0].updatedAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$[1].id")).isEqualTo("9601");
    assertThat(JsonPath.<Object>read(json, "$[1].category")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].importance")).isNull();
  }

  @Test
  @DisplayName("フィードバックが1件もないとき、一覧は200で空の配列を返す")
  void shouldReturnEmptyListWhenNoFeedbacks() throws Exception {
    when(releaseFeedbackQueryService.findAll()).thenReturn(List.of());

    MvcResult result = get("/api/v1/release-feedbacks");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだフィードバックを計画のIDとフィードバックのIDで参照すると、操作者を指定しなくても200でその1件の全属性を返す（IDは文字列）")
  void shouldReturnSelectedFeedback() throws Exception {
    when(releaseFeedbackQueryService.getByReleasePlanIdAndId(PLAN_B_ID, WITH_CODES_ID))
        .thenReturn(withCodes());

    MvcResult result = get("/api/v1/release-plans/9002/feedbacks/9602");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9602");
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$.userName")).isEqualTo("山田 花子");
    assertThat(JsonPath.<Object>read(json, "$.content"))
        .isEqualTo("検索結果の並び順を保存できるようにしてほしい");
    assertThat(JsonPath.<Object>read(json, "$.category")).isEqualTo("FEATURE_REQUEST");
    assertThat(JsonPath.<Object>read(json, "$.importance")).isEqualTo("HIGH");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo(FeedbackStatus.NEW.name());
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-01T09:30:00");
  }

  @Test
  @DisplayName("分類・重要度が未入力のフィードバックを参照すると、200で分類・重要度を null で返す")
  void shouldReturnSelectedFeedbackWithoutCodes() throws Exception {
    when(releaseFeedbackQueryService.getByReleasePlanIdAndId(PLAN_A_ID, WITHOUT_CODES_ID))
        .thenReturn(withoutCodes());

    MvcResult result = get("/api/v1/release-plans/9001/feedbacks/9601");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9601");
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
    assertThat(JsonPath.<Object>read(json, "$.category")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.importance")).isNull();
  }

  @Test
  @DisplayName("フィードバックが計画に存在しない（別の計画に属する場合を含む）とき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenFeedbackMissing() throws Exception {
    when(releaseFeedbackQueryService.getByReleasePlanIdAndId(PLAN_A_ID, WITH_CODES_ID))
        .thenThrow(NotFoundExceptions.feedbackOf(PLAN_A_ID, WITH_CODES_ID));

    MvcResult result = get("/api/v1/release-plans/9001/feedbacks/9602");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.feedbackOf(PLAN_A_ID, WITH_CODES_ID).getMessage());
  }

  @Test
  @DisplayName("リリース計画が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenPlanMissing() throws Exception {
    when(releaseFeedbackQueryService.getByReleasePlanIdAndId(PLAN_A_ID, WITHOUT_CODES_ID))
        .thenThrow(NotFoundExceptions.releasePlan(PLAN_A_ID));

    MvcResult result = get("/api/v1/release-plans/9001/feedbacks/9601");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.releasePlan(PLAN_A_ID).getMessage());
  }

  @Test
  @DisplayName("リリース計画のIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenPlanIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/release-plans/abc/feedbacks/9601");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(releaseFeedbackQueryService);
  }

  @Test
  @DisplayName("フィードバックのIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenFeedbackIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/release-plans/9001/feedbacks/abc");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(releaseFeedbackQueryService);
  }
}
