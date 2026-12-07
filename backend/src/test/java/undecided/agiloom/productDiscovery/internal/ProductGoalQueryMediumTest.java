package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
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
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductGoalQueryService;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Product Goal参照の統合テスト")
class ProductGoalQueryMediumTest {

  @Autowired private CreateProductVisionCommandService createProductVisionCommandService;
  @Autowired private CreateProductGoalCommandService createProductGoalCommandService;
  @Autowired private ProductGoalQueryService productGoalQueryService;
  @Autowired private ProductGoalRepository productGoalRepository;
  @Autowired private ProductVisionRepository productVisionRepository;

  @BeforeEach
  void setUp() {
    productGoalRepository.deleteAll();
    productVisionRepository.deleteAll();
  }

  private SnowflakeId createVision() {
    return createProductVisionCommandService.execute(
        CreateProductVisionCommand.builder()
            .targetUsers("小規模開発チームのリーダー")
            .problem("要求の全体像が共有できず手戻りが多い")
            .futureVision("要求と実装が常につながっている開発")
            .build());
  }

  private SnowflakeId createGoal(SnowflakeId visionId, String title, LocalDate startDate) {
    return createProductGoalCommandService.execute(
        CreateProductGoalCommand.builder()
            .productVisionId(visionId)
            .title(title)
            .description(title + "の説明")
            .startDate(startDate)
            .endDate(startDate.plusMonths(3))
            .build());
  }

  @Test
  @DisplayName("Product Goalを作成したとき、IDで内容と進捗状態を参照できる")
  void shouldFindById() {
    SnowflakeId visionId = createVision();
    SnowflakeId id = createGoal(visionId, "トレースを一元化する", LocalDate.of(2027, 1, 1));

    ProductGoal found = productGoalQueryService.findById(id).orElseThrow();
    assertThat(found.getTitle()).isEqualTo("トレースを一元化する");
    assertThat(found.getStatus()).isEqualTo(ProductGoalStatus.IN_PROGRESS);
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、空を返す")
  void shouldReturnEmptyWhenMissing() {
    assertThat(productGoalQueryService.findById(SnowflakeId.of(1L))).isEmpty();
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、開始日の昇順で全件を返す")
  void shouldSearchAllOrderedByStartDate() {
    SnowflakeId visionId = createVision();
    createGoal(visionId, "後の目標", LocalDate.of(2027, 4, 1));
    createGoal(visionId, "先の目標", LocalDate.of(2027, 1, 1));

    assertThat(productGoalQueryService.search(null, null))
        .extracting(ProductGoal::getTitle)
        .containsExactly("先の目標", "後の目標");
  }

  @Test
  @DisplayName("Product VisionのIDで絞り込んだとき、そのVisionのProduct Goalだけを返す")
  void shouldSearchByProductVisionId() {
    SnowflakeId visionId = createVision();
    createGoal(visionId, "対象の目標", LocalDate.of(2027, 1, 1));

    assertThat(productGoalQueryService.search(visionId, null))
        .extracting(ProductGoal::getTitle)
        .containsExactly("対象の目標");
    assertThat(productGoalQueryService.search(SnowflakeId.of(1L), null)).isEmpty();
  }

  @Test
  @DisplayName("状態で絞り込んだとき、その状態のProduct Goalだけを返す")
  void shouldSearchByStatus() {
    SnowflakeId visionId = createVision();
    createGoal(visionId, "進行中の目標", LocalDate.of(2027, 1, 1));

    assertThat(productGoalQueryService.search(visionId, ProductGoalStatus.IN_PROGRESS))
        .extracting(ProductGoal::getTitle)
        .containsExactly("進行中の目標");
    assertThat(productGoalQueryService.search(null, ProductGoalStatus.ACHIEVED)).isEmpty();
  }
}
