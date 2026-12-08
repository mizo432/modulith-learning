package undecided.agiloom.productDiscovery.internal.presentation;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.productDiscovery.internal.query.ProductGoalQueryService;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ProductGoalQueryControllerのテスト")
class ProductGoalQueryControllerTest {

  private static final SnowflakeId VISION_ID = SnowflakeId.of(900L);

  @Mock private ProductGoalQueryService productGoalQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    ProductGoalQueryController controller =
        new ProductGoalQueryController(productGoalQueryService, new ProductGoalResponseConverter());
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new ProductGoalExceptionHandler())
            .build();
  }

  private ProductGoal goal(long id, String title, ProductGoalStatus status) {
    return ProductGoal.builder()
        .id(SnowflakeId.of(id))
        .productVisionId(VISION_ID)
        .title(title)
        .description("説明")
        .startDate(LocalDate.of(2027, 1, 1))
        .endDate(LocalDate.of(2027, 3, 31))
        .status(status)
        .createdAt(LocalDateTime.of(2026, 12, 7, 17, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 7, 17, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定して参照したとき、200で内容と進捗状態が返る")
  void shouldReturnProductGoal() throws Exception {
    when(productGoalQueryService.findById(SnowflakeId.of(1L)))
        .thenReturn(Optional.of(goal(1L, "トレースを一元化する", ProductGoalStatus.IN_PROGRESS)));

    mockMvc
        .perform(get("/api/v1/product-goals/1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("トレースを一元化する"))
        .andExpect(jsonPath("$.description").value("説明"))
        .andExpect(jsonPath("$.startDate").value("2027-01-01"))
        .andExpect(jsonPath("$.endDate").value("2027-03-31"))
        .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenProductGoalMissing() throws Exception {
    when(productGoalQueryService.findById(SnowflakeId.of(2L))).thenReturn(Optional.empty());

    mockMvc
        .perform(get("/api/v1/product-goals/2"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  @DisplayName("数値でないIDを参照したとき、400が返る")
  void shouldReturnBadRequestWhenIdIsNotNumeric() throws Exception {
    mockMvc.perform(get("/api/v1/product-goals/abc")).andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、全件が返る")
  void shouldReturnAllProductGoals() throws Exception {
    when(productGoalQueryService.search(null, null))
        .thenReturn(
            List.of(
                goal(1L, "目標A", ProductGoalStatus.IN_PROGRESS),
                goal(2L, "目標B", ProductGoalStatus.ACHIEVED)));

    mockMvc
        .perform(get("/api/v1/product-goals"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].title").value("目標A"))
        .andExpect(jsonPath("$[1].title").value("目標B"));
  }

  @Test
  @DisplayName("Product VisionのIDと状態で絞り込んだとき、条件がクエリサービスに渡される")
  void shouldSearchByProductVisionIdAndStatus() throws Exception {
    when(productGoalQueryService.search(VISION_ID, ProductGoalStatus.IN_PROGRESS))
        .thenReturn(List.of(goal(1L, "目標A", ProductGoalStatus.IN_PROGRESS)));

    mockMvc
        .perform(
            get("/api/v1/product-goals")
                .param("productVisionId", "900")
                .param("status", "IN_PROGRESS"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].status").value("IN_PROGRESS"));
  }
}
