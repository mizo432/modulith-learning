package undecided.agiloom.productDiscovery.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.productDiscovery.internal.ProductVisionRepository;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.agiloom.productDiscovery.spi.ProductVisionStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ProductVisionQueryServiceのテスト")
class ProductVisionQueryServiceTest {

  @Mock private ProductVisionRepository productVisionRepository;

  private ProductVisionQueryService service;

  @BeforeEach
  void setUp() {
    service = new ProductVisionQueryService(productVisionRepository);
  }

  @Test
  @DisplayName("Product Visionが作成されているとき、findCurrentで取得できる")
  void shouldFindCurrentProductVision() {
    ProductVision vision =
        ProductVision.builder()
            .id(SnowflakeId.of(900L))
            .targetUsers("対象者")
            .problem("課題")
            .futureVision("将来像")
            .status(ProductVisionStatus.PUBLISHED)
            .createdAt(LocalDateTime.of(2026, 12, 7, 17, 0))
            .updatedAt(LocalDateTime.of(2026, 12, 7, 17, 0))
            .build();
    when(productVisionRepository.findAll()).thenReturn(List.of(vision));

    assertThat(service.findCurrent()).contains(vision);
  }

  @Test
  @DisplayName("Product Visionが未作成のとき、findCurrentは空を返す")
  void shouldReturnEmptyWhenNoProductVision() {
    when(productVisionRepository.findAll()).thenReturn(List.of());

    assertThat(service.findCurrent()).isEmpty();
  }
}
