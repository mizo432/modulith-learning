package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityNotFoundException;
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
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductVisionCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductVisionQueryService;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.agiloom.productDiscovery.spi.ProductVisionStatus;
import undecided.agiloom.productDiscovery.spi.ProductVisionUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, UpdateProductVisionMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Product Vision更新の統合テスト")
class UpdateProductVisionMediumTest {

  static final List<ProductVisionUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ProductVisionUpdatedRecorder productVisionUpdatedRecorder() {
      return new ProductVisionUpdatedRecorder();
    }
  }

  static class ProductVisionUpdatedRecorder {
    @EventListener
    void on(ProductVisionUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreateProductVisionCommandService createProductVisionCommandService;
  @Autowired private UpdateProductVisionCommandService updateProductVisionCommandService;
  @Autowired private ProductVisionQueryService productVisionQueryService;
  @Autowired private ProductVisionRepository productVisionRepository;

  @BeforeEach
  void setUp() {
    productVisionRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createVision() {
    return createProductVisionCommandService.execute(
        CreateProductVisionCommand.builder()
            .targetUsers("旧対象者")
            .problem("旧課題")
            .futureVision("旧将来像")
            .build());
  }

  private UpdateProductVisionCommand updateCommand(SnowflakeId id) {
    return UpdateProductVisionCommand.builder()
        .productVisionId(id)
        .targetUsers("小規模開発チームのリーダー")
        .problem("要求の全体像が共有できず手戻りが多い")
        .futureVision("要求と実装が常につながっている開発")
        .build();
  }

  @Test
  @DisplayName("Product Visionを更新したとき、DBに反映され参照できる")
  void shouldUpdateAndFindProductVision() {
    SnowflakeId id = createVision();

    updateProductVisionCommandService.execute(updateCommand(id));

    ProductVision found = productVisionQueryService.findById(id).orElseThrow();
    assertThat(found.getTargetUsers()).isEqualTo("小規模開発チームのリーダー");
    assertThat(found.getProblem()).isEqualTo("要求の全体像が共有できず手戻りが多い");
    assertThat(found.getFutureVision()).isEqualTo("要求と実装が常につながっている開発");
    assertThat(found.getStatus()).isEqualTo(ProductVisionStatus.PUBLISHED);
  }

  @Test
  @DisplayName("Product Visionを更新したとき、ProductVisionUpdatedイベントが発行される")
  void shouldPublishProductVisionUpdatedEvent() {
    SnowflakeId id = createVision();

    updateProductVisionCommandService.execute(updateCommand(id));

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).productVisionId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).targetUsers()).isEqualTo("小規模開発チームのリーダー");
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("Product Visionが存在しないとき、更新できない")
  void shouldThrowWhenProductVisionNotFound() {
    assertThatThrownBy(
            () -> updateProductVisionCommandService.execute(updateCommand(SnowflakeId.of(999999L))))
        .isInstanceOf(EntityNotFoundException.class);
  }
}
