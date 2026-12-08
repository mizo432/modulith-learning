package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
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
import undecided.agiloom.productDiscovery.internal.query.HypothesisQueryService;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("HypothesisQueryControllerのテスト")
class HypothesisQueryControllerTest {

  @Mock private HypothesisQueryService hypothesisQueryService;

  private MockMvcTester mvc;

  @BeforeEach
  void setUp() {
    HypothesisQueryController controller =
        new HypothesisQueryController(hypothesisQueryService, new HypothesisResponseConverter());
    mvc =
        MockMvcTester.create(
            MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new HypothesisExceptionHandler())
                .build());
  }

  private Hypothesis hypothesis(long id, String title, HypothesisStatus status) {
    return Hypothesis.builder()
        .id(SnowflakeId.of(id))
        .issueId(SnowflakeId.of(900L))
        .title(title)
        .hypothesisContent("仮説内容")
        .verificationMethod("検証方法")
        .status(status)
        .createdAt(LocalDateTime.of(2026, 12, 8, 10, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 8, 10, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定して参照したとき、200で仮説の詳細が返る")
  void shouldReturnHypothesis() {
    when(hypothesisQueryService.findById(SnowflakeId.of(1L)))
        .thenReturn(Optional.of(hypothesis(1L, "分割すれば手戻りが減る", HypothesisStatus.UNVERIFIED)));

    var result = mvc.get().uri("/api/v1/hypotheses/1").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("分割すれば手戻りが減る");
    assertThat(result).bodyJson().extractingPath("$.hypothesisContent").isEqualTo("仮説内容");
    assertThat(result).bodyJson().extractingPath("$.verificationMethod").isEqualTo("検証方法");
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("UNVERIFIED");
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenHypothesisMissing() {
    when(hypothesisQueryService.findById(SnowflakeId.of(2L))).thenReturn(Optional.empty());

    var result = mvc.get().uri("/api/v1/hypotheses/2").exchange();

    assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(404);
  }

  @Test
  @DisplayName("数値でないIDを参照したとき、400が返る")
  void shouldReturnBadRequestWhenIdIsNotNumeric() {
    assertThat(mvc.get().uri("/api/v1/hypotheses/abc").exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、クエリサービスの並びのまま全件が返る")
  void shouldReturnAllHypotheses() {
    when(hypothesisQueryService.search(null, null))
        .thenReturn(
            List.of(
                hypothesis(2L, "仮説B", HypothesisStatus.VERIFYING),
                hypothesis(1L, "仮説A", HypothesisStatus.UNVERIFIED)));

    var result = mvc.get().uri("/api/v1/hypotheses").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(2);
    assertThat(result).bodyJson().extractingPath("$[0].title").isEqualTo("仮説B");
    assertThat(result).bodyJson().extractingPath("$[1].title").isEqualTo("仮説A");
  }

  @Test
  @DisplayName("課題IDと状態で絞り込んだとき、条件がクエリサービスに渡される")
  void shouldSearchByIssueIdAndStatus() {
    when(hypothesisQueryService.search(SnowflakeId.of(900L), HypothesisStatus.SUPPORTED))
        .thenReturn(List.of(hypothesis(1L, "仮説A", HypothesisStatus.SUPPORTED)));

    var result =
        mvc.get()
            .uri("/api/v1/hypotheses")
            .param("issueId", "900")
            .param("status", "SUPPORTED")
            .exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(1);
    assertThat(result).bodyJson().extractingPath("$[0].status").isEqualTo("SUPPORTED");
  }

  @Test
  @DisplayName("数値でない課題IDで絞り込んだとき、400が返る")
  void shouldReturnBadRequestWhenIssueIdIsNotNumeric() {
    assertThat(mvc.get().uri("/api/v1/hypotheses").param("issueId", "abc").exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("未定義の状態で絞り込んだとき、400が返る")
  void shouldReturnBadRequestWhenStatusIsUnknown() {
    assertThat(mvc.get().uri("/api/v1/hypotheses").param("status", "UNKNOWN").exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);
  }
}
