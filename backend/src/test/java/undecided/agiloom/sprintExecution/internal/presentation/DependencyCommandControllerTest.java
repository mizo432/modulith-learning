package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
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
import undecided.agiloom.sprintExecution.internal.command.DefineDependencyCommand;
import undecided.agiloom.sprintExecution.internal.command.DefineDependencyCommandService;
import undecided.agiloom.sprintExecution.internal.query.DependencyQueryService;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("DependencyCommandControllerのテスト（UC-SP-012 依存関係を定義する）")
class DependencyCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"targetItemId":"5002","dependencyType":"BLOCKS",\
      "description":"APIが無いと画面を作れない","actorEmployeeId":"8002"}
      """;

  @Mock private DefineDependencyCommandService defineDependencyCommandService;
  @Mock private DependencyQueryService dependencyQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    DependencyCommandController controller =
        new DependencyCommandController(defineDependencyCommandService, dependencyQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new DependencyExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String itemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/" + sprintId + "/backlog-items/" + itemId + "/dependencies")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private Dependency dependency(SnowflakeId id) {
    LocalDateTime now = LocalDateTime.of(2026, 12, 10, 10, 0);
    return Dependency.create(
        id,
        SnowflakeId.of(5001L),
        SnowflakeId.of(5002L),
        DependencyType.BLOCKS,
        "APIが無いと画面を作れない",
        now,
        now,
        null);
  }

  @Test
  @DisplayName("依存関係を定義したとき、200で定義した依存関係を返す（IDは文字列）")
  void shouldDefineDependency() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    when(defineDependencyCommandService.execute(any())).thenReturn(id);
    when(dependencyQueryService.findById(id)).thenReturn(Optional.of(dependency(id)));

    MvcResult result = post("1001", "5001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"7001\"")
        .contains("\"sourceItemId\":\"5001\"")
        .contains("\"targetItemId\":\"5002\"")
        .contains("\"dependencyType\":\"BLOCKS\"")
        .contains("\"description\":\"APIが無いと画面を作れない\"");
    ArgumentCaptor<DefineDependencyCommand> captor =
        ArgumentCaptor.forClass(DefineDependencyCommand.class);
    verify(defineDependencyCommandService).execute(captor.capture());
    DefineDependencyCommand command = captor.getValue();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getSourceItemId()).isEqualTo(SnowflakeId.of(5001L));
    assertThat(command.getTargetItemId()).isEqualTo(SnowflakeId.of(5002L));
    assertThat(command.getDependencyType()).isEqualTo(DependencyType.BLOCKS);
    assertThat(command.getDescription()).isEqualTo("APIが無いと画面を作れない");
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("必須項目（依存先・種類・操作者）が未入力のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenRequiredMissing() throws Exception {
    assertProblem(
        post("1001", "5001", "{\"dependencyType\":\"BLOCKS\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(
        post("1001", "5001", "{\"targetItemId\":\"5002\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(
        post("1001", "5001", "{\"targetItemId\":\"5002\",\"dependencyType\":\"BLOCKS\"}"), 400);
    verifyNoInteractions(defineDependencyCommandService);
  }

  @Test
  @DisplayName("種類が区分値に無いとき、400のProblem Detailsとなる")
  void shouldReturnBadRequestWhenTypeUnknown() throws Exception {
    assertProblem(
        post(
            "1001",
            "5001",
            "{\"targetItemId\":\"5002\",\"dependencyType\":\"PRECEDES\",\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(defineDependencyCommandService);
  }

  @Test
  @DisplayName("説明が最大文字数を超えるとき、400のProblem Detailsとなる")
  void shouldReturnBadRequestWhenDescriptionTooLong() throws Exception {
    String tooLong = "a".repeat(Dependency.DESCRIPTION_MAX_LENGTH + 1);

    assertProblem(
        post(
            "1001",
            "5001",
            "{\"targetItemId\":\"5002\",\"dependencyType\":\"BLOCKS\",\"description\":\""
                + tooLong
                + "\",\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(defineDependencyCommandService);
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(post("abc", "5001", VALID_BODY), 400);
    assertProblem(post("1001", "abc", VALID_BODY), 400);
    verifyNoInteractions(defineDependencyCommandService);
  }

  @Test
  @DisplayName("自己参照などの入力不正（IllegalArgumentException）のとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIllegalArgument() throws Exception {
    when(defineDependencyCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("self"));

    assertProblem(post("1001", "5001", VALID_BODY), 400);
  }

  @Test
  @DisplayName("スプリントや項目が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(defineDependencyCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Backlog item not found: 5002"));

    MvcResult result = post("1001", "5001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("5002");
  }

  @Test
  @DisplayName("循環参照・重複（IllegalStateException）のとき、409のProblem Detailsを返す")
  void shouldReturnConflict() throws Exception {
    when(defineDependencyCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Circular dependency is not allowed"));

    MvcResult result = post("1001", "5001", VALID_BODY);

    assertProblem(result, 409);
    assertThat(result.getResponse().getContentAsString()).contains("Circular");
  }
}
