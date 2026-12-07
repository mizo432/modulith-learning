package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityNotFoundException;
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
import undecided.agiloom.productDiscovery.internal.query.ProductGoalQueryService;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalCreated;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ProductGoalMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Product Goal作成の統合テスト")
class ProductGoalMediumTest {

  static final List<ProductGoalCreated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ProductGoalCreatedRecorder productGoalCreatedRecorder() {
      return new ProductGoalCreatedRecorder();
    }
  }

  static class ProductGoalCreatedRecorder {
    @EventListener
    void on(ProductGoalCreated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreateProductVisionCommandService createProductVisionCommandService;
  @Autowired private CreateProductGoalCommandService createProductGoalCommandService;
  @Autowired private ProductGoalQueryService productGoalQueryService;
  @Autowired private ProductGoalRepository productGoalRepository;
  @Autowired private ProductVisionRepository productVisionRepository;

  @BeforeEach
  void setUp() {
    productGoalRepository.deleteAll();
    productVisionRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createVision() {
    return createProductVisionCommandService.execute(
        CreateProductVisionCommand.builder()
            .targetUsers("小規模開発チームのリーダー")
            .problem("要求の全体像が共有できず手戻りが多い")
            .futureVision("要求と実装が常につながっている開発")
            .build());
  }

  private CreateProductGoalCommand command(SnowflakeId visionId) {
    return CreateProductGoalCommand.builder()
        .productVisionId(visionId)
        .title("要求と実装のトレースを一元化する")
        .description("要求から実装までの対応関係を画面で追えるようにする")
        .startDate(LocalDate.of(2027, 1, 1))
        .endDate(LocalDate.of(2027, 3, 31))
        .build();
  }

  @Test
  @DisplayName("Product Goalを作成したとき、DBに保存され参照できる")
  void shouldPersistAndFindProductGoal() {
    SnowflakeId visionId = createVision();

    SnowflakeId id = createProductGoalCommandService.execute(command(visionId));

    ProductGoal found = productGoalQueryService.findById(id).orElseThrow();
    assertThat(found.getProductVisionId()).isEqualTo(visionId);
    assertThat(found.getTitle()).isEqualTo("要求と実装のトレースを一元化する");
    assertThat(found.getDescription()).isEqualTo("要求から実装までの対応関係を画面で追えるようにする");
    assertThat(found.getStartDate()).isEqualTo(LocalDate.of(2027, 1, 1));
    assertThat(found.getEndDate()).isEqualTo(LocalDate.of(2027, 3, 31));
    assertThat(found.getStatus()).isEqualTo(ProductGoalStatus.IN_PROGRESS);
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("Product Goalを作成したとき、ProductGoalCreatedイベントが発行される")
  void shouldPublishProductGoalCreatedEvent() {
    SnowflakeId visionId = createVision();

    SnowflakeId id = createProductGoalCommandService.execute(command(visionId));

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).productGoalId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).productVisionId()).isEqualTo(visionId);
    assertThat(RECORDED_EVENTS.get(0).status()).isEqualTo(ProductGoalStatus.IN_PROGRESS);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("1つのProduct Visionに複数のProduct Goalを作成できる")
  void shouldCreateMultipleGoalsForOneVision() {
    SnowflakeId visionId = createVision();

    createProductGoalCommandService.execute(command(visionId));
    createProductGoalCommandService.execute(command(visionId));

    assertThat(productGoalRepository.count()).isEqualTo(2L);
  }

  @Test
  @DisplayName("Product Visionが存在しないとき、Product Goalは作成できない")
  void shouldThrowWhenProductVisionNotFound() {
    assertThatThrownBy(
            () -> createProductGoalCommandService.execute(command(SnowflakeId.of(999999L))))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(productGoalRepository.count()).isZero();
  }
}
