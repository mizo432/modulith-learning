package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.releaseManagement.spi.UsageChecked;

/**
 * ES-07 に接続できない場合の利用状況の確認（UC-AD-009 代替フロー3a）の統合テスト。
 *
 * <p>ES-07 の接続先を到達できないアドレスに向け、実際の Bean 配線（UsageAnalyticsClientConfig の RestClient、設定キー
 * {@code agiloom.usage-analytics.base-url}・{@code agiloom.usage-analytics.api-key}）で接続に失敗したとき、API が 502（RFC 9457）を
 * 返し、利用状況を登録せず EVT-AD-006 も発行しないことを確かめる（先例: ExecuteDeployPipelineFailureMediumTest）。利用者は再試行
 * できるため、同じ機能・測定期間への再確認も同じく 502 になり、行は増えない（失敗が単一性の判定に残らない）。
 */
@Tag("medium")
@SpringBootTest(
    classes = ModulithDemoApplication.class,
    properties = {
      "agiloom.usage-analytics.base-url=http://127.0.0.1:1",
      "agiloom.usage-analytics.api-key=usage-secret-key-782"
    })
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  CheckUsageAnalyticsFailureMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("ES-07 に接続できない場合の利用状況の確認の統合テスト（UC-AD-009 代替フロー3a）")
class CheckUsageAnalyticsFailureMediumTest {

  static final List<UsageChecked> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    UsageCheckedFailureRecorder usageCheckedFailureRecorder() {
      return new UsageCheckedFailureRecorder();
    }
  }

  static class UsageCheckedFailureRecorder {
    @EventListener
    void on(UsageChecked event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final String API_KEY = "usage-secret-key-782";
  private static final String FEATURE_NAME = "UC-AD-009 接続失敗統合テスト用機能";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  private MvcResult post() throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post("/api/v1/usages")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"featureName\":\"%s\",\"periodStart\":\"2026-11-01\",\"periodEnd\":\"2026-11-30\"}"
                            .formatted(FEATURE_NAME)))
            .andReturn();
    entityManager.flush();
    return result;
  }

  private long countInDb() {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.usages WHERE feature_name = ?",
            Long.class,
            FEATURE_NAME));
  }

  @Test
  @DisplayName("ES-07に接続できないとき、502（problem+json）となり、利用状況は登録されずイベントも発行されない（代替フロー3a）")
  void shouldReturnBadGatewayWithoutRegistering() throws Exception {
    MvcResult result = post();

    assertThat(result.getResponse().getStatus()).isEqualTo(502);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("502の応答には、接続先のアドレスとAPIキーを含めず、再試行を促すエラーメッセージを返す（代替フロー3a）")
  void shouldNotExposeInternalDetails() throws Exception {
    MvcResult result = post();

    String body = result.getResponse().getContentAsString();
    assertThat(body).doesNotContain(API_KEY).doesNotContain("127.0.0.1");
    assertThat(JsonPath.<String>read(body, "$.detail")).isNotBlank().contains("再試行");
  }

  @Test
  @DisplayName("利用者が再試行しても、接続できない間は毎回502となり（409にならない）、行は増えない（代替フロー3a ユーザーが再試行する）")
  void shouldStayUnregisteredOnRetry() throws Exception {
    MvcResult first = post();
    MvcResult retry = post();

    assertThat(first.getResponse().getStatus()).isEqualTo(502);
    assertThat(retry.getResponse().getStatus()).isEqualTo(502);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
