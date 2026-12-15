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
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.agiloom.releaseManagement.spi.HypothesisVerificationStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証の参照系API（UC-AD-014 仮説検証結果を参照する）のテスト。
 *
 * <p>例外ハンドラ（{@link ReleasePlanExceptionHandler}）を組み込み、404・400 が RFC 9457（Problem Details）になることを確かめる。
 * 例外ハンドラは対象のコントローラーを限定しているため、新しいコントローラーが対象に含まれていなければこのテストは失敗する。
 * 操作者を指定せずに参照できること（役割で絞り込まないこと、UC-AD-014 関連アクター・制約1）も、要求に操作者を含めずに確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("HypothesisVerificationQueryControllerのテスト（UC-AD-014 仮説検証結果を参照する）")
class HypothesisVerificationQueryControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(9002L);
  private static final SnowflakeId CREATOR_A_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId CREATOR_B_ID = SnowflakeId.of(8004L);
  private static final SnowflakeId IN_PROGRESS_ID = SnowflakeId.of(9401L);
  private static final SnowflakeId COMPLETED_ID = SnowflakeId.of(9402L);

  private static final LocalDateTime IN_PROGRESS_CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime COMPLETED_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 30);

  @Mock private HypothesisVerificationQueryService hypothesisVerificationQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new HypothesisVerificationQueryController(hypothesisVerificationQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** 検証結果が未入力の、検証中の仮説検証（計画 A）。 */
  private static HypothesisVerification inProgress() {
    return HypothesisVerification.record(
        IN_PROGRESS_ID,
        PLAN_A_ID,
        "オンボーディング改善",
        "チュートリアルを短くすると初週の継続率が上がる",
        "初週の継続率が 5 ポイント上がる",
        null,
        CREATOR_A_ID,
        IN_PROGRESS_CREATED_AT);
  }

  /** 検証結果が入力された、検証完了の仮説検証（計画 B）。 */
  private static HypothesisVerification completed() {
    return HypothesisVerification.record(
        COMPLETED_ID,
        PLAN_B_ID,
        "価格表示の変更",
        "月額表示を年額表示に変えると有料転換率が上がる",
        "有料転換率が 2 ポイント上がる",
        "有料転換率は 0.5 ポイントしか上がらなかった",
        CREATOR_B_ID,
        COMPLETED_CREATED_AT);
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
  @DisplayName("一覧は、操作者を指定しなくても200で、サービスが返した検証中・検証完了の仮説検証をその順のまま返す")
  void shouldListVerificationsInServiceOrder() throws Exception {
    // サービスが返す順と ID の大小を揃えず、コントローラが並べ替えたり状態で絞ったりしないことを確かめる
    when(hypothesisVerificationQueryService.findAll())
        .thenReturn(List.of(completed(), inProgress()));

    MvcResult result = get("/api/v1/hypothesis-verifications");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$[*].id")).containsExactly("9402", "9401");
    assertThat(JsonPath.<List<Object>>read(json, "$[*].status"))
        .containsExactly(
            HypothesisVerificationStatus.COMPLETED.name(),
            HypothesisVerificationStatus.IN_PROGRESS.name());
    assertThat(JsonPath.<List<Object>>read(json, "$[*].releasePlanId"))
        .containsExactly("9002", "9001");
  }

  @Test
  @DisplayName("一覧の各要素は、仮説検証の全属性と計画のIDを持ち（IDと作成者は文字列）、未入力の検証結果は null で返す")
  void shouldListAllAttributesOfEachVerification() throws Exception {
    when(hypothesisVerificationQueryService.findAll())
        .thenReturn(List.of(completed(), inProgress()));

    MvcResult result = get("/api/v1/hypothesis-verifications");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$[0].id")).isEqualTo("9402");
    assertThat(JsonPath.<Object>read(json, "$[0].releasePlanId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$[0].hypothesisName")).isEqualTo("価格表示の変更");
    assertThat(JsonPath.<Object>read(json, "$[0].hypothesisContent"))
        .isEqualTo("月額表示を年額表示に変えると有料転換率が上がる");
    assertThat(JsonPath.<Object>read(json, "$[0].expectedResult")).isEqualTo("有料転換率が 2 ポイント上がる");
    assertThat(JsonPath.<Object>read(json, "$[0].verificationResult"))
        .isEqualTo("有料転換率は 0.5 ポイントしか上がらなかった");
    assertThat(JsonPath.<Object>read(json, "$[0].status"))
        .isEqualTo(HypothesisVerificationStatus.COMPLETED.name());
    assertThat(JsonPath.<Object>read(json, "$[0].createdBy")).isEqualTo("8004");
    assertThat(JsonPath.<Object>read(json, "$[0].createdAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$[0].updatedAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$[1].id")).isEqualTo("9401");
    assertThat(JsonPath.<Object>read(json, "$[1].verificationResult")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].status"))
        .isEqualTo(HypothesisVerificationStatus.IN_PROGRESS.name());
  }

  @Test
  @DisplayName("仮説検証が1件もないとき、一覧は200で空の配列を返す")
  void shouldReturnEmptyListWhenNoVerifications() throws Exception {
    when(hypothesisVerificationQueryService.findAll()).thenReturn(List.of());

    MvcResult result = get("/api/v1/hypothesis-verifications");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだ仮説検証を計画のIDと仮説検証のIDで参照すると、操作者を指定しなくても200でその1件の全属性（仮説・期待結果・検証結果・状態）を返す（IDは文字列）")
  void shouldReturnSelectedCompletedVerification() throws Exception {
    when(hypothesisVerificationQueryService.getByReleasePlanIdAndId(PLAN_B_ID, COMPLETED_ID))
        .thenReturn(completed());

    MvcResult result = get("/api/v1/release-plans/9002/hypothesis-verifications/9402");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9402");
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$.hypothesisName")).isEqualTo("価格表示の変更");
    assertThat(JsonPath.<Object>read(json, "$.hypothesisContent"))
        .isEqualTo("月額表示を年額表示に変えると有料転換率が上がる");
    assertThat(JsonPath.<Object>read(json, "$.expectedResult")).isEqualTo("有料転換率が 2 ポイント上がる");
    assertThat(JsonPath.<Object>read(json, "$.verificationResult"))
        .isEqualTo("有料転換率は 0.5 ポイントしか上がらなかった");
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(HypothesisVerificationStatus.COMPLETED.name());
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8004");
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-01T09:30:00");
  }

  @Test
  @DisplayName("検証中の仮説検証を参照すると、200で検証結果を null、状態を検証中のコード値で返す")
  void shouldReturnSelectedInProgressVerification() throws Exception {
    when(hypothesisVerificationQueryService.getByReleasePlanIdAndId(PLAN_A_ID, IN_PROGRESS_ID))
        .thenReturn(inProgress());

    MvcResult result = get("/api/v1/release-plans/9001/hypothesis-verifications/9401");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9401");
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
    assertThat(JsonPath.<Object>read(json, "$.verificationResult")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(HypothesisVerificationStatus.IN_PROGRESS.name());
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8003");
  }

  @Test
  @DisplayName("仮説検証が計画に存在しない（別の計画に属する場合を含む）とき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenVerificationMissing() throws Exception {
    when(hypothesisVerificationQueryService.getByReleasePlanIdAndId(PLAN_A_ID, COMPLETED_ID))
        .thenThrow(NotFoundExceptions.hypothesisVerificationOf(PLAN_A_ID, COMPLETED_ID));

    MvcResult result = get("/api/v1/release-plans/9001/hypothesis-verifications/9402");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(
            NotFoundExceptions.hypothesisVerificationOf(PLAN_A_ID, COMPLETED_ID).getMessage());
  }

  @Test
  @DisplayName("リリース計画が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenPlanMissing() throws Exception {
    when(hypothesisVerificationQueryService.getByReleasePlanIdAndId(PLAN_A_ID, IN_PROGRESS_ID))
        .thenThrow(NotFoundExceptions.releasePlan(PLAN_A_ID));

    MvcResult result = get("/api/v1/release-plans/9001/hypothesis-verifications/9401");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.releasePlan(PLAN_A_ID).getMessage());
  }

  @Test
  @DisplayName("リリース計画のIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenPlanIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/release-plans/abc/hypothesis-verifications/9401");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(hypothesisVerificationQueryService);
  }

  @Test
  @DisplayName("仮説検証のIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenVerificationIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/release-plans/9001/hypothesis-verifications/abc");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(hypothesisVerificationQueryService);
  }
}
