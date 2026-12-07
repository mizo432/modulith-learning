package undecided.agiloom.productDiscovery.internal.presentation;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.productDiscovery.internal.query.ProductVisionQueryService;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.agiloom.productDiscovery.spi.ProductVisionStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ProductVisionQueryControllerのテスト")
class ProductVisionQueryControllerTest {

  @Mock private ProductVisionQueryService productVisionQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    ProductVisionQueryController controller =
        new ProductVisionQueryController(
            productVisionQueryService, new ProductVisionResponseConverter());
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new ProductVisionExceptionHandler())
            .build();
  }

  @Test
  @DisplayName("現在のProduct Visionを参照したとき、200で内容が返る")
  void shouldReturnCurrentProductVision() throws Exception {
    ProductVision vision =
        ProductVision.builder()
            .id(SnowflakeId.of(900L))
            .targetUsers("小規模開発チームのリーダー")
            .problem("要求の全体像が共有できず手戻りが多い")
            .futureVision("要求と実装が常につながっている開発")
            .status(ProductVisionStatus.PUBLISHED)
            .createdAt(LocalDateTime.of(2026, 12, 7, 17, 0))
            .updatedAt(LocalDateTime.of(2026, 12, 7, 17, 0))
            .build();
    when(productVisionQueryService.findCurrent()).thenReturn(Optional.of(vision));

    mockMvc
        .perform(get("/api/v1/product-visions"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.targetUsers").value("小規模開発チームのリーダー"))
        .andExpect(jsonPath("$.problem").value("要求の全体像が共有できず手戻りが多い"))
        .andExpect(jsonPath("$.futureVision").value("要求と実装が常につながっている開発"))
        .andExpect(jsonPath("$.status").value("PUBLISHED"));
  }

  @Test
  @DisplayName("Product Visionが未作成のとき、404が返る")
  void shouldReturnNotFoundWhenNoProductVision() throws Exception {
    when(productVisionQueryService.findCurrent()).thenReturn(Optional.empty());

    mockMvc.perform(get("/api/v1/product-visions")).andExpect(status().isNotFound());
  }
}
