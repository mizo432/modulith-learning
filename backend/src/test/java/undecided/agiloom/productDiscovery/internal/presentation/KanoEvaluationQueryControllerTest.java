package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.productDiscovery.internal.query.KanoEvaluationQueryService;
import undecided.agiloom.productDiscovery.spi.KanoAnswer;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoResponse;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("KanoEvaluationQueryControllerのテスト")
class KanoEvaluationQueryControllerTest {

  @Mock private KanoEvaluationQueryService kanoEvaluationQueryService;

  private MockMvcTester mvc;

  @BeforeEach
  void setUp() {
    KanoEvaluationQueryController controller =
        new KanoEvaluationQueryController(
            kanoEvaluationQueryService, new KanoEvaluationResponseConverter());
    mvc =
        MockMvcTester.create(
            MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new KanoEvaluationExceptionHandler())
                .build());
  }

  /** 回答を指定した場合は評価済み、null の場合は未評価の Kano評価を返す。 */
  private KanoEvaluation kanoEvaluation(long id, @Nullable KanoResponse response) {
    KanoEvaluation kanoEvaluation =
        KanoEvaluation.builder()
            .id(SnowflakeId.of(id))
            .requestId(SnowflakeId.of(900L))
            .questionId("Q-" + id)
            .functionalQuestion("CSVで出力できたら、どう感じますか？")
            .nonFunctionalQuestion("CSVで出力できなかったら、どう感じますか？")
            .createdAt(LocalDateTime.of(2026, 12, 9, 10, 0))
            .updatedAt(LocalDateTime.of(2026, 12, 9, 10, 0))
            .build();
    if (response != null) {
      kanoEvaluation.evaluate(List.of(response), LocalDateTime.of(2026, 12, 9, 11, 0));
    }
    return kanoEvaluation;
  }

  private static KanoResponse attractive() {
    return new KanoResponse(KanoAnswer.LIKE, KanoAnswer.NEUTRAL);
  }

  @Test
  @DisplayName("IDを指定して参照したとき、200でKano分類結果を含む詳細が返る")
  void shouldReturnKanoEvaluation() {
    when(kanoEvaluationQueryService.findById(SnowflakeId.of(1L)))
        .thenReturn(Optional.of(kanoEvaluation(1L, attractive())));

    var result = mvc.get().uri("/api/v1/kano-evaluations/1").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.requestId").isNotNull();
    assertThat(result).bodyJson().extractingPath("$.questionId").isEqualTo("Q-1");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.functionalQuestion")
        .isEqualTo("CSVで出力できたら、どう感じますか？");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.nonFunctionalQuestion")
        .isEqualTo("CSVで出力できなかったら、どう感じますか？");
    assertThat(result).bodyJson().extractingPath("$.responseCount").isEqualTo(1);
    assertThat(result).bodyJson().extractingPath("$.classification").isEqualTo("ATTRACTIVE");
  }

  @Test
  @DisplayName("未評価のKano評価を参照したとき、200で回答数・分類が未設定のまま返る")
  void shouldReturnUnevaluatedKanoEvaluation() {
    when(kanoEvaluationQueryService.findById(SnowflakeId.of(3L)))
        .thenReturn(Optional.of(kanoEvaluation(3L, null)));

    var result = mvc.get().uri("/api/v1/kano-evaluations/3").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.responseCount").isNull();
    assertThat(result).bodyJson().extractingPath("$.classification").isNull();
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenKanoEvaluationMissing() {
    when(kanoEvaluationQueryService.findById(SnowflakeId.of(2L))).thenReturn(Optional.empty());

    var result = mvc.get().uri("/api/v1/kano-evaluations/2").exchange();

    assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(404);
  }

  @Test
  @DisplayName("数値でないIDを参照したとき、400がProblem Detailsで返る")
  void shouldReturnBadRequestWhenIdIsNotNumeric() {
    var result = mvc.get().uri("/api/v1/kano-evaluations/abc").exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、クエリサービスの並びのまま全件が返る")
  void shouldReturnAllKanoEvaluations() {
    when(kanoEvaluationQueryService.search(null, null))
        .thenReturn(List.of(kanoEvaluation(2L, attractive()), kanoEvaluation(1L, null)));

    var result = mvc.get().uri("/api/v1/kano-evaluations").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(2);
    assertThat(result).bodyJson().extractingPath("$[0].questionId").isEqualTo("Q-2");
    assertThat(result).bodyJson().extractingPath("$[0].classification").isEqualTo("ATTRACTIVE");
    assertThat(result).bodyJson().extractingPath("$[1].questionId").isEqualTo("Q-1");
    assertThat(result).bodyJson().extractingPath("$[1].classification").isNull();
  }

  @Test
  @DisplayName("要望IDと分類で絞り込んだとき、条件がクエリサービスに渡される")
  void shouldSearchByRequestIdAndClassification() {
    when(kanoEvaluationQueryService.search(SnowflakeId.of(900L), KanoClassification.ATTRACTIVE))
        .thenReturn(List.of(kanoEvaluation(1L, attractive())));

    var result =
        mvc.get()
            .uri("/api/v1/kano-evaluations")
            .param("requestId", "900")
            .param("classification", "ATTRACTIVE")
            .exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(1);
    assertThat(result).bodyJson().extractingPath("$[0].classification").isEqualTo("ATTRACTIVE");
  }

  @Test
  @DisplayName("数値でない要望IDで絞り込んだとき、400が返る")
  void shouldReturnBadRequestWhenRequestIdIsNotNumeric() {
    assertThat(mvc.get().uri("/api/v1/kano-evaluations").param("requestId", "abc").exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("未定義の分類で絞り込んだとき、400が返る")
  void shouldReturnBadRequestWhenClassificationIsUnknown() {
    assertThat(
            mvc.get().uri("/api/v1/kano-evaluations").param("classification", "UNKNOWN").exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);
  }
}
