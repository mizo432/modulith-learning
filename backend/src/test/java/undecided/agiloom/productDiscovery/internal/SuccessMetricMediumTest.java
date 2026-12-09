package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterSuccessMetricCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterSuccessMetricCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateSuccessMetricCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateSuccessMetricCommandService;
import undecided.agiloom.productDiscovery.internal.query.SuccessMetricQueryService;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.agiloom.productDiscovery.spi.SuccessMetricRegistered;
import undecided.agiloom.productDiscovery.spi.SuccessMetricUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, SuccessMetricMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("成功指標登録・更新の統合テスト")
class SuccessMetricMediumTest {

  static final List<SuccessMetricRegistered> RECORDED_EVENTS = new CopyOnWriteArrayList<>();
  static final List<SuccessMetricUpdated> RECORDED_UPDATED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    SuccessMetricRegisteredRecorder successMetricRegisteredRecorder() {
      return new SuccessMetricRegisteredRecorder();
    }
  }

  static class SuccessMetricRegisteredRecorder {
    @EventListener
    void on(SuccessMetricRegistered event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(SuccessMetricUpdated event) {
      RECORDED_UPDATED_EVENTS.add(event);
    }
  }

  @Autowired private CreateProductVisionCommandService createProductVisionCommandService;
  @Autowired private CreateProductGoalCommandService createProductGoalCommandService;
  @Autowired private RegisterSuccessMetricCommandService registerSuccessMetricCommandService;
  @Autowired private UpdateSuccessMetricCommandService updateSuccessMetricCommandService;
  @Autowired private SuccessMetricQueryService successMetricQueryService;
  @Autowired private SuccessMetricRepository successMetricRepository;
  @Autowired private EntityManager entityManager;

  private SnowflakeId productGoalId;

  @BeforeEach
  void setUp() {
    successMetricRepository.deleteAll();
    RECORDED_EVENTS.clear();
    RECORDED_UPDATED_EVENTS.clear();
    SnowflakeId visionId =
        createProductVisionCommandService.execute(
            CreateProductVisionCommand.builder()
                .targetUsers("小規模開発チームのリーダー")
                .problem("要求の全体像が共有できず手戻りが多い")
                .futureVision("要求と実装が常につながっている開発")
                .build());
    productGoalId =
        createProductGoalCommandService.execute(
            CreateProductGoalCommand.builder()
                .productVisionId(visionId)
                .title("要求と実装のトレースを一元化する")
                .description("要求から実装までの対応関係を画面で追えるようにする")
                .startDate(LocalDate.of(2027, 1, 1))
                .endDate(LocalDate.of(2027, 3, 31))
                .build());
  }

  private RegisterSuccessMetricCommand command() {
    return RegisterSuccessMetricCommand.builder()
        .productGoalId(productGoalId)
        .name("週次アクティブユーザー数")
        .definition("1週間に1回以上ログインしたユーザーの数")
        .unit("人")
        .baseline(new BigDecimal("9999999999999999.9999"))
        .targetValue(new BigDecimal("-0.0001"))
        .dataSource("アクセスログ")
        .updateFrequency("WEEKLY")
        .build();
  }

  @Test
  @DisplayName("成功指標を登録したとき、DBに保存され参照できる")
  void shouldPersistAndFindSuccessMetric() {
    SnowflakeId id = registerSuccessMetricCommandService.execute(command());
    // 1次キャッシュを捨て、DB から読み直した値（NUMERIC(20,4) の往復）を検証する
    entityManager.flush();
    entityManager.clear();

    SuccessMetric found = successMetricQueryService.findById(id).orElseThrow();
    assertThat(found.getProductGoalId()).isEqualTo(productGoalId);
    assertThat(found.getName()).isEqualTo("週次アクティブユーザー数");
    assertThat(found.getDefinition()).isEqualTo("1週間に1回以上ログインしたユーザーの数");
    assertThat(found.getUnit()).isEqualTo("人");
    assertThat(found.getBaseline()).isEqualByComparingTo("9999999999999999.9999");
    assertThat(found.getTargetValue()).isEqualByComparingTo("-0.0001");
    assertThat(found.getDataSource()).isEqualTo("アクセスログ");
    assertThat(found.getUpdateFrequency()).isEqualTo("WEEKLY");
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("成功指標を登録したとき、SuccessMetricRegisteredイベントが発行される")
  void shouldPublishSuccessMetricRegisteredEvent() {
    SnowflakeId id = registerSuccessMetricCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).successMetricId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).productGoalId()).isEqualTo(productGoalId);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("1つのProduct Goalに複数の成功指標を登録できる")
  void shouldRegisterMultipleSuccessMetricsForOneProductGoal() {
    registerSuccessMetricCommandService.execute(command());
    registerSuccessMetricCommandService.execute(command());

    assertThat(successMetricRepository.count()).isEqualTo(2L);
  }

  @Test
  @DisplayName("存在しないProduct Goalを指定したとき、EntityNotFoundExceptionとなり保存されない")
  void shouldThrowWhenProductGoalNotFound() {
    RegisterSuccessMetricCommand command = command();
    command.setProductGoalId(SnowflakeId.of(999_999L));

    assertThatThrownBy(() -> registerSuccessMetricCommandService.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(successMetricRepository.count()).isZero();
  }

  private UpdateSuccessMetricCommand updateCommand(SnowflakeId id) {
    return UpdateSuccessMetricCommand.builder()
        .successMetricId(id)
        .name("月次アクティブユーザー数")
        .definition("1か月に1回以上ログインしたユーザーの数")
        .baseline(new BigDecimal("150.25"))
        .targetValue(new BigDecimal("500"))
        .dataSource("認証ログ")
        .updateFrequency("MONTHLY")
        .build();
  }

  @Test
  @DisplayName("成功指標を更新したとき、DBに反映され所属Product Goalと登録日時は変わらない")
  void shouldPersistUpdatedSuccessMetric() {
    SnowflakeId id = registerSuccessMetricCommandService.execute(command());
    entityManager.flush();
    entityManager.clear();
    SuccessMetric before = successMetricQueryService.findById(id).orElseThrow();
    entityManager.clear();

    updateSuccessMetricCommandService.execute(updateCommand(id));
    entityManager.flush();
    entityManager.clear();

    SuccessMetric found = successMetricQueryService.findById(id).orElseThrow();
    assertThat(found.getProductGoalId()).isEqualTo(productGoalId);
    assertThat(found.getName()).isEqualTo("月次アクティブユーザー数");
    assertThat(found.getDefinition()).isEqualTo("1か月に1回以上ログインしたユーザーの数");
    assertThat(found.getUnit()).isNull();
    assertThat(found.getBaseline()).isEqualByComparingTo("150.25");
    assertThat(found.getTargetValue()).isEqualByComparingTo("500");
    assertThat(found.getDataSource()).isEqualTo("認証ログ");
    assertThat(found.getUpdateFrequency()).isEqualTo("MONTHLY");
    assertThat(found.getCreatedAt()).isEqualTo(before.getCreatedAt());
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("成功指標を更新したとき、SuccessMetricUpdatedイベントが発行される")
  void shouldPublishSuccessMetricUpdatedEvent() {
    SnowflakeId id = registerSuccessMetricCommandService.execute(command());

    updateSuccessMetricCommandService.execute(updateCommand(id));

    assertThat(RECORDED_UPDATED_EVENTS).hasSize(1);
    assertThat(RECORDED_UPDATED_EVENTS.get(0).successMetricId()).isEqualTo(id);
    assertThat(RECORDED_UPDATED_EVENTS.get(0).productGoalId()).isEqualTo(productGoalId);
    assertThat(RECORDED_UPDATED_EVENTS.get(0).name()).isEqualTo("月次アクティブユーザー数");
    assertThat(RECORDED_UPDATED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("存在しない成功指標を更新したとき、EntityNotFoundExceptionとなりイベントは発行されない")
  void shouldThrowWhenSuccessMetricNotFound() {
    assertThatThrownBy(
            () -> updateSuccessMetricCommandService.execute(updateCommand(SnowflakeId.of(999_999L))))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_UPDATED_EVENTS).isEmpty();
  }
}
