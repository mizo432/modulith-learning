package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductGoalQueryService;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ProductGoalCommandControllerのテスト")
class ProductGoalCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"productVisionId":"900","title":"目標名","description":"目標説明",\
      "startDate":"2027-01-01","endDate":"2027-03-31"}
      """;

  private static final String VALID_UPDATE_BODY =
      """
      {"title":"新目標名","description":"新目標説明",\
      "startDate":"2027-04-01","endDate":"2027-06-30","status":"ACHIEVED"}
      """;

  @Mock private CreateProductGoalCommandService createProductGoalCommandService;
  @Mock private UpdateProductGoalCommandService updateProductGoalCommandService;
  @Mock private ProductGoalQueryService productGoalQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    ProductGoalCommandController controller =
        new ProductGoalCommandController(
            createProductGoalCommandService,
            updateProductGoalCommandService,
            productGoalQueryService,
            new ProductGoalResponseConverter());
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new ProductGoalExceptionHandler())
            .build();
  }

  private MvcResult post(String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/product-goals")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String productGoalId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/product-goals/" + productGoalId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  @Test
  @DisplayName("Product Goalを作成したとき、200で作成したProduct Goalを返す")
  void shouldCreateProductGoal() throws Exception {
    SnowflakeId goalId = SnowflakeId.of(901L);
    LocalDateTime now = LocalDateTime.of(2026, 12, 7, 18, 0);
    ProductGoal goal =
        ProductGoal.builder()
            .id(goalId)
            .productVisionId(SnowflakeId.of(900L))
            .title("目標名")
            .description("目標説明")
            .startDate(LocalDate.of(2027, 1, 1))
            .endDate(LocalDate.of(2027, 3, 31))
            .status(ProductGoalStatus.IN_PROGRESS)
            .createdAt(now)
            .updatedAt(now)
            .build();
    when(createProductGoalCommandService.execute(any())).thenReturn(goalId);
    when(productGoalQueryService.findById(goalId)).thenReturn(Optional.of(goal));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"title\":\"目標名\"")
        .contains("\"status\":\"IN_PROGRESS\"")
        .contains("\"startDate\":\"2027-01-01\"");
    ArgumentCaptor<CreateProductGoalCommand> captor =
        ArgumentCaptor.forClass(CreateProductGoalCommand.class);
    verify(createProductGoalCommandService).execute(captor.capture());
    CreateProductGoalCommand command = captor.getValue();
    assertThat(command.getProductVisionId()).isEqualTo(SnowflakeId.of(900L));
    assertThat(command.getTitle()).isEqualTo("目標名");
    assertThat(command.getDescription()).isEqualTo("目標説明");
    assertThat(command.getStartDate()).isEqualTo(LocalDate.of(2027, 1, 1));
    assertThat(command.getEndDate()).isEqualTo(LocalDate.of(2027, 3, 31));
  }

  @Test
  @DisplayName("目標名が空のとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestWhenTitleIsBlank() throws Exception {
    MvcResult result = post(VALID_BODY.replace("\"title\":\"目標名\"", "\"title\":\"\""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(createProductGoalCommandService);
  }

  @Test
  @DisplayName("開始日が未指定のとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestWhenStartDateIsMissing() throws Exception {
    MvcResult result = post(VALID_BODY.replace("\"startDate\":\"2027-01-01\",", ""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(createProductGoalCommandService);
  }

  @Test
  @DisplayName("コマンドがIllegalArgumentExceptionを投げたとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnIllegalArgument() throws Exception {
    when(createProductGoalCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("endDate must not be before startDate"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("Product Visionが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenProductVisionMissing() throws Exception {
    when(createProductGoalCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Product Vision not found: 900"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("コマンドがIllegalStateExceptionを投げたとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnIllegalState() throws Exception {
    when(createProductGoalCommandService.execute(any()))
        .thenThrow(new IllegalStateException("conflict"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("Product Goalを更新したとき、200で再読込したProduct Goalを返す")
  void shouldUpdateProductGoal() throws Exception {
    SnowflakeId goalId = SnowflakeId.of(901L);
    ProductGoal goal =
        ProductGoal.builder()
            .id(goalId)
            .productVisionId(SnowflakeId.of(900L))
            .title("新目標名")
            .description("新目標説明")
            .startDate(LocalDate.of(2027, 4, 1))
            .endDate(LocalDate.of(2027, 6, 30))
            .status(ProductGoalStatus.ACHIEVED)
            .createdAt(LocalDateTime.of(2026, 12, 1, 9, 0))
            .updatedAt(LocalDateTime.of(2026, 12, 7, 19, 0))
            .build();
    when(updateProductGoalCommandService.execute(any())).thenReturn(goalId);
    when(productGoalQueryService.findById(goalId)).thenReturn(Optional.of(goal));

    MvcResult result = put("901", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"title\":\"新目標名\"")
        .contains("\"status\":\"ACHIEVED\"")
        .contains("\"endDate\":\"2027-06-30\"");
    ArgumentCaptor<UpdateProductGoalCommand> captor =
        ArgumentCaptor.forClass(UpdateProductGoalCommand.class);
    verify(updateProductGoalCommandService).execute(captor.capture());
    UpdateProductGoalCommand command = captor.getValue();
    assertThat(command.getProductGoalId()).isEqualTo(goalId);
    assertThat(command.getTitle()).isEqualTo("新目標名");
    assertThat(command.getDescription()).isEqualTo("新目標説明");
    assertThat(command.getStartDate()).isEqualTo(LocalDate.of(2027, 4, 1));
    assertThat(command.getEndDate()).isEqualTo(LocalDate.of(2027, 6, 30));
    assertThat(command.getStatus()).isEqualTo(ProductGoalStatus.ACHIEVED);
  }

  @Test
  @DisplayName("更新で目標名が空のとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestOnUpdateWhenTitleIsBlank() throws Exception {
    MvcResult result =
        put("901", VALID_UPDATE_BODY.replace("\"title\":\"新目標名\"", "\"title\":\"\""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(updateProductGoalCommandService);
  }

  @Test
  @DisplayName("更新で状態が未指定のとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestOnUpdateWhenStatusIsMissing() throws Exception {
    MvcResult result = put("901", VALID_UPDATE_BODY.replace(",\"status\":\"ACHIEVED\"", ""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(updateProductGoalCommandService);
  }

  @Test
  @DisplayName("更新対象のProduct Goalが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenProductGoalMissing() throws Exception {
    when(updateProductGoalCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Product Goal not found: 901"));

    MvcResult result = put("901", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("終端状態のProduct Goalを更新したとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenProductGoalIsTerminal() throws Exception {
    when(updateProductGoalCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Product Goal is already ACHIEVED"));

    MvcResult result = put("901", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }
}
