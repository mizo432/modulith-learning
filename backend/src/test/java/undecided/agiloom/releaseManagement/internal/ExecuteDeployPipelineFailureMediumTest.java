package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.releaseManagement.spi.DeployExecuted;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ES-04 に接続できない場合のデプロイ実行（UC-AD-007 代替フロー4a）の統合テスト。
 *
 * <p>ES-04 の接続先を到達できないアドレスに向け、実際の Bean 配線（DeployPipelineClientConfig の RestClient）で接続に失敗したとき、
 * API が 502（RFC 9457）を返し、デプロイ結果を登録せず EVT-AD-005 も発行しないことを確かめる（先例:
 * CheckBuildDeployStatusMediumTest）。利用者は再試行できるため、同じ計画への再実行も同じく 502 になり、行は増えない。
 */
@Tag("medium")
@SpringBootTest(
    classes = ModulithDemoApplication.class,
    properties = {
      "agiloom.ci-cd.base-url=http://127.0.0.1:1",
      "agiloom.ci-cd.access-token=ci-secret-token-780"
    })
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  ExecuteDeployPipelineFailureMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("ES-04 に接続できない場合のデプロイ実行の統合テスト（UC-AD-007 代替フロー4a）")
class ExecuteDeployPipelineFailureMediumTest {

  static final List<DeployExecuted> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    DeployExecutedFailureRecorder deployExecutedFailureRecorder() {
      return new DeployExecutedFailureRecorder();
    }
  }

  static class DeployExecutedFailureRecorder {
    @EventListener
    void on(DeployExecuted event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_160_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_160_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_160_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final String TOKEN = "ci-secret-token-780";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_600_000L;
  private SnowflakeId releasePlanId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("ADデプロイ接続失敗統合テスト用プロダクト")
                .description("UC-AD-007")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("ADデプロイ接続失敗統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("PO")
            .smEmployeeId(SM_ID)
            .smName("SM")
            .memberEmployeeIds(List.of(PO_ID, SM_ID, DEVELOPER_ID))
            .product(product)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    releasePlanId = SnowflakeId.of(nextId++);
    entityManager.persist(
        ReleasePlan.plan(
            releasePlanId,
            product.getId(),
            "2027年1月リリース",
            "1.2.0",
            LocalDate.of(2027, 1, 15),
            null,
            PO_ID,
            CREATED_AT));
    entityManager.flush();
  }

  private MvcResult post() throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/release-plans/" + releasePlanId.value() + "/deploy-results")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"actorEmployeeId\":\"%d\",\"environment\":\"ステージング\",\"deployVersion\":\"1.2.0\"}"
                            .formatted(DEVELOPER_ID.value())))
            .andReturn();
    entityManager.flush();
    return result;
  }

  private long countInDb() {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.deploy_results WHERE release_plan_id = ?",
            Long.class,
            releasePlanId.value()));
  }

  @Test
  @DisplayName("ES-04に接続できないとき、502（problem+json）となり、デプロイ結果は登録されずイベントも発行されない（代替フロー4a）")
  void shouldReturnBadGatewayWithoutRegistering() throws Exception {
    MvcResult result = post();

    assertThat(result.getResponse().getStatus()).isEqualTo(502);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("502の応答には、接続先のアドレスとアクセストークンを含めない")
  void shouldNotExposeInternalDetails() throws Exception {
    MvcResult result = post();

    String body = result.getResponse().getContentAsString();
    assertThat(body).doesNotContain(TOKEN).doesNotContain("127.0.0.1");
    assertThat(JsonPath.<String>read(body, "$.detail")).isNotBlank();
  }

  @Test
  @DisplayName("利用者が再試行しても、接続できない間は毎回502となり、行は増えない（代替フロー4a ユーザーが再試行する）")
  void shouldStayUnregisteredOnRetry() throws Exception {
    MvcResult first = post();
    MvcResult retry = post();

    assertThat(first.getResponse().getStatus()).isEqualTo(502);
    assertThat(retry.getResponse().getStatus()).isEqualTo(502);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
