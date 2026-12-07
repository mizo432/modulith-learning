package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductVisionQueryService;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.agiloom.productDiscovery.spi.ProductVisionStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Product Vision参照の統合テスト")
class ProductVisionQueryMediumTest {

  @Autowired private CreateProductVisionCommandService createProductVisionCommandService;
  @Autowired private ProductVisionQueryService productVisionQueryService;
  @Autowired private ProductVisionRepository productVisionRepository;

  @BeforeEach
  void setUp() {
    productVisionRepository.deleteAll();
  }

  @Test
  @DisplayName("Product Visionを作成したとき、findCurrentで参照できる")
  void shouldFindCurrentProductVision() {
    SnowflakeId id =
        createProductVisionCommandService.execute(
            CreateProductVisionCommand.builder()
                .targetUsers("小規模開発チームのリーダー")
                .problem("要求の全体像が共有できず手戻りが多い")
                .futureVision("要求と実装が常につながっている開発")
                .build());

    ProductVision found = productVisionQueryService.findCurrent().orElseThrow();
    assertThat(found.getId()).isEqualTo(id);
    assertThat(found.getTargetUsers()).isEqualTo("小規模開発チームのリーダー");
    assertThat(found.getStatus()).isEqualTo(ProductVisionStatus.PUBLISHED);
  }

  @Test
  @DisplayName("Product Visionが未作成のとき、findCurrentは空を返す")
  void shouldReturnEmptyWhenNoProductVision() {
    assertThat(productVisionQueryService.findCurrent()).isEmpty();
  }
}
