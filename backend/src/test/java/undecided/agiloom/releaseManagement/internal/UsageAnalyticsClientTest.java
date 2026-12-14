package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import undecided.agiloom.releaseManagement.spi.Usage;

/**
 * ES-07（分析システム）から利用状況を取得するクライアントのテスト（UC-AD-009 基本フロー3、代替フロー3a、制約1・2）。
 *
 * <p>ES-07 の API は RDRA に定義がないため、計画で仮定した契約（{@code GET /usages?featureName=…&periodStart=yyyy-MM-dd
 * &periodEnd=yyyy-MM-dd}、ヘッダー {@code X-API-Key}、応答 {@code {usageCount, activeUserCount, accessTrend,
 * averageUsageMinutes}}、すべて任意）で確かめる。クライアントは値をそのまま返し、利用状況として記録できるかの判定は Usage が担う
 * （CheckUsageCommandServiceTest で確かめる）。接続・応答の失敗はすべて {@link UsageAnalyticsException} に包み、例外メッセージに
 * API キーを含めない。
 */
@Tag("small")
@DisplayName("ES-07 利用状況取得クライアントのテスト（UC-AD-009 利用状況を確認する）")
class UsageAnalyticsClientTest {

  private static final String BASE_URL = "http://analytics.example.com";
  private static final String USAGES_PATH = "/usages";
  private static final String API_KEY_HEADER = "X-API-Key";
  private static final String API_KEY = "usage-secret-key-782";
  private static final String FEATURE_NAME = "リリースノート 作成&参照";
  private static final LocalDate PERIOD_START = LocalDate.of(2026, 11, 1);
  private static final LocalDate PERIOD_END = LocalDate.of(2026, 11, 30);

  private static final String FULL_RESPONSE =
      "{\"usageCount\":1234,\"activeUserCount\":56,\"accessTrend\":\"増加\",\"averageUsageMinutes\":12.5}";

  private RestClient.Builder builder;
  private MockRestServiceServer server;

  @BeforeEach
  void setUp() {
    builder = RestClient.builder().baseUrl(BASE_URL);
    server = MockRestServiceServer.bindTo(builder).build();
  }

  private UsageAnalyticsClient client(@Nullable String apiKey) {
    return new UsageAnalyticsClient(builder.build(), apiKey);
  }

  private UsageAnalyticsResult fetch(@Nullable String apiKey) {
    return client(apiKey).fetchUsage(FEATURE_NAME, PERIOD_START, PERIOD_END);
  }

  /** ES-07 の利用状況 API（クエリ付きの GET /usages）への要求であることを確かめる。 */
  private static RequestMatcher toUsages() {
    return request ->
        assertThat(request.getURI().toString()).startsWith(BASE_URL + USAGES_PATH + "?");
  }

  private void respondWith(String json) {
    server
        .expect(toUsages())
        .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
  }

  /** 送った要求の URI のクエリパラメーターを、デコードした値で返す。 */
  private static Map<String, String> decodedQuery(URI uri) {
    return UriComponentsBuilder.fromUri(uri).build().getQueryParams().toSingleValueMap().entrySet()
        .stream()
        .collect(
            Collectors.toMap(
                Map.Entry::getKey,
                entry -> UriUtils.decode(entry.getValue(), StandardCharsets.UTF_8)));
  }

  @Test
  @DisplayName("利用状況を取得するとき、GET /usages に機能名・測定期間開始・測定期間終了（yyyy-MM-dd）をクエリで送る（基本フロー3）")
  void shouldRequestUsageWithFeatureAndPeriod() {
    List<URI> requested = new ArrayList<>();
    server
        .expect(toUsages())
        .andExpect(method(HttpMethod.GET))
        .andExpect(request -> requested.add(request.getURI()))
        .andRespond(withSuccess(FULL_RESPONSE, MediaType.APPLICATION_JSON));

    fetch(API_KEY);

    server.verify();
    assertThat(requested).hasSize(1);
    URI uri = requested.get(0);
    assertThat(uri.getPath()).isEqualTo(USAGES_PATH);
    assertThat(decodedQuery(uri))
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "featureName", FEATURE_NAME,
                "periodStart", "2026-11-01",
                "periodEnd", "2026-11-30"));
  }

  @Test
  @DisplayName("ES-07 が利用状況を返したとき、利用頻度・アクティブユーザー数・アクセス傾向・平均利用時間をそのまま結果にする")
  void shouldConvertResponse() {
    respondWith(FULL_RESPONSE);

    UsageAnalyticsResult result = fetch(API_KEY);

    server.verify();
    assertThat(result.usageCount()).isEqualTo(1234);
    assertThat(result.activeUserCount()).isEqualTo(56);
    assertThat(result.accessTrend()).isEqualTo("増加");
    assertThat(result.averageUsageMinutes()).isEqualTo(12.5);
  }

  @Test
  @DisplayName("ES-07 の応答の項目がない・nullのとき、未設定（null）の結果にする（INF-AD-04 任意項目）。未知の項目は無視する")
  void shouldAcceptMissingOptionalValues() {
    respondWith("{\"usageCount\":null,\"unknownField\":\"x\"}");

    UsageAnalyticsResult result = fetch(API_KEY);

    assertThat(result.usageCount()).isNull();
    assertThat(result.activeUserCount()).isNull();
    assertThat(result.accessTrend()).isNull();
    assertThat(result.averageUsageMinutes()).isNull();
  }

  @Test
  @DisplayName("ES-07 の値が0のとき、0のまま結果にする")
  void shouldKeepZeroValues() {
    respondWith(
        "{\"usageCount\":0,\"activeUserCount\":0,\"accessTrend\":\"横ばい\",\"averageUsageMinutes\":0.0}");

    UsageAnalyticsResult result = fetch(API_KEY);

    assertThat(result.usageCount()).isZero();
    assertThat(result.activeUserCount()).isZero();
    assertThat(result.averageUsageMinutes()).isZero();
  }

  @Test
  @DisplayName("アクセス傾向が最大文字数ちょうどのとき、そのまま結果にする（ADR-002）")
  void shouldAcceptMaxLengthAccessTrend() {
    String accessTrend = "増".repeat(Usage.ACCESS_TREND_MAX_LENGTH);
    respondWith("{\"accessTrend\":\"" + accessTrend + "\"}");

    assertThat(fetch(API_KEY).accessTrend()).isEqualTo(accessTrend);
  }

  @Test
  @DisplayName("API キーが設定されているとき、X-API-Key ヘッダーで送る（制約2 ES-07 への接続権限、ES-07 APIキー認証）")
  void shouldSendApiKeyWhenConfigured() {
    List<@Nullable String> apiKeys = new ArrayList<>();
    server
        .expect(toUsages())
        .andExpect(request -> apiKeys.add(request.getHeaders().getFirst(API_KEY_HEADER)))
        .andRespond(withSuccess(FULL_RESPONSE, MediaType.APPLICATION_JSON));

    fetch(API_KEY);

    server.verify();
    assertThat(apiKeys).containsExactly(API_KEY);
  }

  @Test
  @DisplayName("API キーが未設定（null）・空白のとき、X-API-Key ヘッダーを送らない")
  void shouldNotSendApiKeyWithoutKey() {
    server
        .expect(toUsages())
        .andExpect(headerDoesNotExist(API_KEY_HEADER))
        .andRespond(withSuccess(FULL_RESPONSE, MediaType.APPLICATION_JSON));
    fetch(null);
    server.verify();
    server.reset();
    server
        .expect(toUsages())
        .andExpect(headerDoesNotExist(API_KEY_HEADER))
        .andRespond(withSuccess(FULL_RESPONSE, MediaType.APPLICATION_JSON));

    fetch(" ");

    server.verify();
  }

  @Test
  @DisplayName("API キーをAuthorizationヘッダーやクエリに載せない（ヘッダーX-API-Keyだけで送る）")
  void shouldNotLeakApiKeyIntoOtherPlaces() {
    List<URI> requested = new ArrayList<>();
    server
        .expect(toUsages())
        .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
        .andExpect(request -> requested.add(request.getURI()))
        .andRespond(withSuccess(FULL_RESPONSE, MediaType.APPLICATION_JSON));

    fetch(API_KEY);

    server.verify();
    assertThat(requested).singleElement().asString().doesNotContain(API_KEY);
  }

  // ---- 接続エラー（代替フロー3a） ----

  @Test
  @DisplayName("ES-07 が500を返したとき、UsageAnalyticsExceptionを投げ、メッセージにAPIキーを含めない（代替フロー3a）")
  void shouldThrowOnServerError() {
    server
        .expect(toUsages())
        .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

    assertThatThrownBy(() -> fetch(API_KEY))
        .isInstanceOf(UsageAnalyticsException.class)
        .hasMessageNotContaining(API_KEY);
    server.verify();
  }

  @Test
  @DisplayName("ES-07 が401を返したとき（接続権限なし、制約2）、UsageAnalyticsExceptionを投げ、メッセージにAPIキーを含めない")
  void shouldThrowOnUnauthorized() {
    server
        .expect(toUsages())
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

    assertThatThrownBy(() -> fetch(API_KEY))
        .isInstanceOf(UsageAnalyticsException.class)
        .hasMessageNotContaining(API_KEY);
  }

  @Test
  @DisplayName("ES-07 に接続できないとき、UsageAnalyticsExceptionを投げ、メッセージにAPIキーを含めない（代替フロー3a）")
  void shouldThrowOnConnectionFailure() {
    server
        .expect(toUsages())
        .andRespond(withException(new ConnectException("Connection refused")));

    assertThatThrownBy(() -> fetch(API_KEY))
        .isInstanceOf(UsageAnalyticsException.class)
        .hasMessageNotContaining(API_KEY);
  }

  // ---- 本文のない応答 ----

  @Test
  @DisplayName("ES-07 の応答に本文がないとき、UsageAnalyticsExceptionを投げる")
  void shouldThrowWhenBodyEmpty() {
    server
        .expect(toUsages())
        .andRespond(withSuccess());

    assertThatThrownBy(() -> fetch(API_KEY)).isInstanceOf(UsageAnalyticsException.class);
  }

  @Test
  @DisplayName("UsageAnalyticsExceptionは、400・409に変換される例外型を継承しない")
  void exceptionShouldNotBeArgumentOrStateException() {
    UsageAnalyticsException exception =
        new UsageAnalyticsException("ES-07 error", new IOException());

    assertThat(exception)
        .isInstanceOf(RuntimeException.class)
        .isNotInstanceOf(IllegalArgumentException.class)
        .isNotInstanceOf(IllegalStateException.class);
  }
}
