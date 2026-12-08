package undecided.agiloom.productDiscovery.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ProductGoalQueryServiceのテスト")
class ProductGoalQueryServiceTest {

  private static final Sort EXPECTED_SORT =
      Sort.by(Sort.Order.asc("startDate"), Sort.Order.asc("createdAt"));
  private static final SnowflakeId VISION_ID = SnowflakeId.of(900L);

  @Mock private ProductGoalRepository productGoalRepository;

  private ProductGoalQueryService service;

  @BeforeEach
  void setUp() {
    service = new ProductGoalQueryService(productGoalRepository);
  }

  private ProductGoal goal(long id, ProductGoalStatus status) {
    return ProductGoal.builder()
        .id(SnowflakeId.of(id))
        .productVisionId(VISION_ID)
        .title("目標" + id)
        .description("説明" + id)
        .startDate(LocalDate.of(2027, 1, 1))
        .endDate(LocalDate.of(2027, 3, 31))
        .status(status)
        .createdAt(LocalDateTime.of(2026, 12, 7, 17, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 7, 17, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定したとき、findByIdで該当のProduct Goalを返す")
  void shouldFindById() {
    ProductGoal goal = goal(1L, ProductGoalStatus.IN_PROGRESS);
    when(productGoalRepository.findById(SnowflakeId.of(1L))).thenReturn(Optional.of(goal));

    assertThat(service.findById(SnowflakeId.of(1L))).contains(goal);
  }

  @Test
  @DisplayName("条件を指定しないとき、全件を開始日→作成日時の昇順で返す")
  void shouldSearchAllWhenNoCondition() {
    List<ProductGoal> goals = List.of(goal(1L, ProductGoalStatus.IN_PROGRESS));
    when(productGoalRepository.findAll(EXPECTED_SORT)).thenReturn(goals);

    assertThat(service.search(null, null)).isEqualTo(goals);
  }

  @Test
  @DisplayName("Product VisionのIDを指定したとき、そのVisionのProduct Goalを返す")
  void shouldSearchByProductVisionId() {
    List<ProductGoal> goals = List.of(goal(1L, ProductGoalStatus.IN_PROGRESS));
    when(productGoalRepository.findByProductVisionId(VISION_ID, EXPECTED_SORT)).thenReturn(goals);

    assertThat(service.search(VISION_ID, null)).isEqualTo(goals);
  }

  @Test
  @DisplayName("状態を指定したとき、その状態のProduct Goalを返す")
  void shouldSearchByStatus() {
    List<ProductGoal> goals = List.of(goal(2L, ProductGoalStatus.ACHIEVED));
    when(productGoalRepository.findByStatus(ProductGoalStatus.ACHIEVED, EXPECTED_SORT))
        .thenReturn(goals);

    assertThat(service.search(null, ProductGoalStatus.ACHIEVED)).isEqualTo(goals);
  }

  @Test
  @DisplayName("Product VisionのIDと状態を指定したとき、両方に合致するProduct Goalを返す")
  void shouldSearchByProductVisionIdAndStatus() {
    List<ProductGoal> goals = List.of(goal(1L, ProductGoalStatus.IN_PROGRESS));
    when(productGoalRepository.findByProductVisionIdAndStatus(
            VISION_ID, ProductGoalStatus.IN_PROGRESS, EXPECTED_SORT))
        .thenReturn(goals);

    assertThat(service.search(VISION_ID, ProductGoalStatus.IN_PROGRESS)).isEqualTo(goals);
  }
}
