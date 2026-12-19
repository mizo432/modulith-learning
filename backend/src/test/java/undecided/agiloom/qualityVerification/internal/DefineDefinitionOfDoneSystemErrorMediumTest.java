package undecided.agiloom.qualityVerification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Definition of Done の定義（UC-QL-001）で、「定義済み」以外のシステムエラーが業務競合として扱われないことの統合テスト。
 *
 * <p>採番処理（{@link SnowflakeIdGenerator#nextIdValue()}）は、時計が逆行すると {@link IllegalStateException}（"clock moved
 * backwards"）を投げる。これは業務競合ではなくシステムエラーのため、実際のアドバイス構成（QualityVerificationExceptionHandler と
 * GlobalExceptionHandler の両方が有効な状態）で、409・{@code w.ag.ql.2003}・WARN にならず、500 と ERROR になることを確かめる
 * （spec1033-task.md「業務競合は409」「業務エラーは WARN、システムエラーは ERROR を境界で記録」、docs/plans/issue-1033-plan.md D10）。
 * 採番の失敗を起こすため、このテストクラスの中だけ採番を {@link MockitoBean} に置き換える。テストデータの ID は固定値で作る。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Definition of Done定義のシステムエラーの統合テスト（UC-QL-001）")
class DefineDefinitionOfDoneSystemErrorMediumTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(6_000_001L);
  private static final SnowflakeId TEAM_ID = SnowflakeId.of(6_000_002L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1_600_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_600_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_600_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final String SYSTEM_ERROR_MESSAGE = "clock moved backwards";

  /** GlobalExceptionHandler が使う ExceptionLogger のロガー名（ApplicationConfig.EXCEPTION_LOGGER_NAME）。 */
  private static final String EXCEPTION_LOGGER_NAME = "EXCEPTION_LOGGER_NAME";

  @MockitoBean private SnowflakeIdGenerator snowflakeIdGenerator;

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private Logger handlerLogger;
  private Logger exceptionLogger;
  private ListAppender<ILoggingEvent> handlerAppender;
  private ListAppender<ILoggingEvent> exceptionAppender;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    Product product =
        productRepository.save(
            Product.builder()
                .id(PRODUCT_ID)
                .name("QL DoDシステムエラー統合テスト用プロダクト")
                .description("UC-QL-001")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(TEAM_ID)
            .name("QL DoDシステムエラー統合テスト用チーム")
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
    entityManager.flush();

    handlerLogger = (Logger) LoggerFactory.getLogger(QualityVerificationExceptionHandler.class);
    handlerAppender = attach(handlerLogger);
    exceptionLogger = (Logger) LoggerFactory.getLogger(EXCEPTION_LOGGER_NAME);
    exceptionAppender = attach(exceptionLogger);
  }

  @AfterEach
  void tearDown() {
    handlerLogger.detachAppender(handlerAppender);
    exceptionLogger.detachAppender(exceptionAppender);
  }

  private static ListAppender<ILoggingEvent> attach(Logger logger) {
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    return appender;
  }

  private MvcResult post() throws Exception {
    String body =
        "{\"actorEmployeeId\":\"%d\",\"title\":\"チームの完成の定義\",\"criteria\":[\"コードレビュー済み\"]}"
            .formatted(SM_ID.value());
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/scrum-teams/" + TEAM_ID.value() + "/definition-of-done")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    entityManager.flush();
    return result;
  }

  @Test
  @DisplayName("SMが未定義のチームに定義するとき採番がIllegalStateExceptionを投げたら、409・w.ag.ql.2003・WARNにせず、500で内部の文言を返さず、ERRORで記録し、行を作らない")
  void shouldReturnInternalServerErrorWhenIdGenerationFails() throws Exception {
    when(snowflakeIdGenerator.nextIdValue())
        .thenThrow(new IllegalStateException(SYSTEM_ERROR_MESSAGE));

    MvcResult result = post();

    assertThat(result.getResponse().getStatus()).isEqualTo(500);
    String body = result.getResponse().getContentAsString();
    Map<String, Object> problem = JsonPath.read(body, "$");
    assertThat(problem.get("title")).isEqualTo("Internal Server Error");
    assertThat(problem.get("errorCode")).isEqualTo("INTERNAL_ERROR");
    assertThat(problem).doesNotContainKey("messageId");
    assertThat(body).doesNotContain(SYSTEM_ERROR_MESSAGE).doesNotContain("w.ag.ql.2003");
    assertThat(handlerAppender.list)
        .noneMatch(event -> event.getLevel() == Level.WARN);
    assertThat(exceptionAppender.list)
        .anyMatch(event -> event.getLevel() == Level.ERROR);
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM undecided_ag.definitions_of_done WHERE scrum_team_id = ?",
                Integer.class,
                TEAM_ID.value()))
        .isZero();
  }
}
