package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import undecided.agiloom.productDiscovery.internal.query.ProductVisionQueryService;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.agiloom.productDiscovery.spi.ProductVisionCreated;
import undecided.agiloom.productDiscovery.spi.ProductVisionStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ProductVisionMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Product Vision作成の統合テスト")
class ProductVisionMediumTest {

  static final List<ProductVisionCreated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ProductVisionCreatedRecorder productVisionCreatedRecorder() {
      return new ProductVisionCreatedRecorder();
    }
  }

  static class ProductVisionCreatedRecorder {
    @EventListener
    void on(ProductVisionCreated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreateProductVisionCommandService createProductVisionCommandService;
  @Autowired private ProductVisionQueryService productVisionQueryService;
  @Autowired private ProductVisionRepository productVisionRepository;

  @BeforeEach
  void setUp() {
    productVisionRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private CreateProductVisionCommand command() {
    return CreateProductVisionCommand.builder()
        .targetUsers("小規模開発チームのリーダー")
        .problem("要求の全体像が共有できず手戻りが多い")
        .futureVision("要求と実装が常につながっている開発")
        .build();
  }

  @Test
  @DisplayName("Product Visionを作成したとき、DBに保存され参照できる")
  void shouldPersistAndFindProductVision() {
    SnowflakeId id = createProductVisionCommandService.execute(command());

    ProductVision found = productVisionQueryService.findById(id).orElseThrow();
    assertThat(found.getTargetUsers()).isEqualTo("小規模開発チームのリーダー");
    assertThat(found.getProblem()).isEqualTo("要求の全体像が共有できず手戻りが多い");
    assertThat(found.getFutureVision()).isEqualTo("要求と実装が常につながっている開発");
    assertThat(found.getStatus()).isEqualTo(ProductVisionStatus.PUBLISHED);
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("Product Visionを作成したとき、ProductVisionCreatedイベントが発行される")
  void shouldPublishProductVisionCreatedEvent() {
    SnowflakeId id = createProductVisionCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).productVisionId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).targetUsers()).isEqualTo("小規模開発チームのリーダー");
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("Product Visionが既に作成されているとき、2件目は作成できない")
  void shouldRejectSecondProductVision() {
    createProductVisionCommandService.execute(command());

    assertThatThrownBy(() -> createProductVisionCommandService.execute(command()))
        .isInstanceOf(IllegalStateException.class);
  }
}
