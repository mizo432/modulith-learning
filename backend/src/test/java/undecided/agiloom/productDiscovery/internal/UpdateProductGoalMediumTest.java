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
import undecided.agiloom.productDiscovery.internal.command.UpdateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductGoalQueryService;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.agiloom.productDiscovery.spi.ProductGoalUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, UpdateProductGoalMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Product Goal更新の統合テスト")
class UpdateProductGoalMediumTest {

  static final List<ProductGoalUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ProductGoalUpdatedRecorder productGoalUpdatedRecorder() {
      return new ProductGoalUpdatedRecorder();
    }
  }

  static class ProductGoalUpdatedRecorder {
    @EventListener
    void on(ProductGoalUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreateProductVisionCommandService createProductVisionCommandService;
  @Autowired private CreateProductGoalCommandService createProductGoalCommandService;
  @Autowired private UpdateProductGoalCommandService updateProductGoalCommandService;
  @Autowired private ProductGoalQueryService productGoalQueryService;
  @Autowired private ProductGoalRepository productGoalRepository;
  @Autowired private ProductVisionRepository productVisionRepository;

  private SnowflakeId visionId;
  private SnowflakeId goalId;

  @BeforeEach
  void setUp() {
    productGoalRepository.deleteAll();
    productVisionRepository.deleteAll();
    RECORDED_EVENTS.clear();
    visionId =
        createProductVisionCommandService.execute(
            CreateProductVisionCommand.builder()
                .targetUsers("小規模開発チームのリーダー")
                .problem("要求の全体像が共有できず手戻りが多い")
                .futureVision("要求と実装が常につながっている開発")
                .build());
    goalId =
        createProductGoalCommandService.execute(
            CreateProductGoalCommand.builder()
                .productVisionId(visionId)
                .title("要求と実装のトレースを一元化する")
                .description("要求から実装までの対応関係を画面で追えるようにする")
                .startDate(LocalDate.of(2027, 1, 1))
                .endDate(LocalDate.of(2027, 3, 31))
                .build());
  }

  private UpdateProductGoalCommand command(SnowflakeId id, ProductGoalStatus status) {
    return UpdateProductGoalCommand.builder()
        .productGoalId(id)
        .title("トレースの可視化を全チームに広げる")
        .description("全チームが要求と実装の対応関係を画面で追えるようにする")
        .startDate(LocalDate.of(2027, 4, 1))
        .endDate(LocalDate.of(2027, 6, 30))
        .status(status)
        .build();
  }

  @Test
  @DisplayName("Product Goalを更新したとき、更新内容がDBに保存され参照できる")
  void shouldPersistUpdatedProductGoal() {
    updateProductGoalCommandService.execute(command(goalId, ProductGoalStatus.ACHIEVED));

    ProductGoal found = productGoalQueryService.findById(goalId).orElseThrow();
    assertThat(found.getProductVisionId()).isEqualTo(visionId);
    assertThat(found.getTitle()).isEqualTo("トレースの可視化を全チームに広げる");
    assertThat(found.getDescription()).isEqualTo("全チームが要求と実装の対応関係を画面で追えるようにする");
    assertThat(found.getStartDate()).isEqualTo(LocalDate.of(2027, 4, 1));
    assertThat(found.getEndDate()).isEqualTo(LocalDate.of(2027, 6, 30));
    assertThat(found.getStatus()).isEqualTo(ProductGoalStatus.ACHIEVED);
  }

  @Test
  @DisplayName("Product Goalを更新したとき、ProductGoalUpdatedイベントが発行される")
  void shouldPublishProductGoalUpdatedEvent() {
    updateProductGoalCommandService.execute(command(goalId, ProductGoalStatus.CANCELLED));

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).productGoalId()).isEqualTo(goalId);
    assertThat(RECORDED_EVENTS.get(0).productVisionId()).isEqualTo(visionId);
    assertThat(RECORDED_EVENTS.get(0).status()).isEqualTo(ProductGoalStatus.CANCELLED);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("達成したProduct Goalは、それ以降更新できない")
  void shouldNotUpdateAchievedGoal() {
    updateProductGoalCommandService.execute(command(goalId, ProductGoalStatus.ACHIEVED));

    assertThatThrownBy(
            () ->
                updateProductGoalCommandService.execute(
                    command(goalId, ProductGoalStatus.ACHIEVED)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("Product Goalが存在しないとき、更新できない")
  void shouldThrowWhenProductGoalNotFound() {
    assertThatThrownBy(
            () ->
                updateProductGoalCommandService.execute(
                    command(SnowflakeId.of(999999L), ProductGoalStatus.IN_PROGRESS)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
