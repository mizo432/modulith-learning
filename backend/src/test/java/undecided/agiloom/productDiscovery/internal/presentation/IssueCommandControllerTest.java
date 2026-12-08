package undecided.agiloom.productDiscovery.internal.presentation;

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
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.IssueQueryService;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題のコマンド系 API の更新（PUT /api/v1/issues/{issueId}、UC-DIS-008）のテストです（#843）。 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("IssueCommandControllerのテスト")
class IssueCommandControllerTest {

  private static final String VALID_UPDATE_BODY =
      """
      {"title":"新課題名","background":"新背景","impact":"新影響","status":"RESOLVED"}
      """;

  @Mock private RegisterIssueCommandService registerIssueCommandService;
  @Mock private UpdateIssueCommandService updateIssueCommandService;
  @Mock private IssueQueryService issueQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    IssueCommandController controller =
        new IssueCommandController(
            registerIssueCommandService,
            updateIssueCommandService,
            issueQueryService,
            new IssueResponseConverter());
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new IssueExceptionHandler())
            .build();
  }

  private MvcResult put(String issueId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/issues/" + issueId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  @Test
  @DisplayName("課題を更新したとき、200で再読込した課題を返す")
  void shouldUpdateIssue() throws Exception {
    SnowflakeId issueId = SnowflakeId.of(843L);
    Issue issue =
        Issue.builder()
            .id(issueId)
            .title("新課題名")
            .background("新背景")
            .impact("新影響")
            .reporter("山田 花子")
            .status(IssueStatus.RESOLVED)
            .createdAt(LocalDateTime.of(2026, 12, 7, 21, 30))
            .updatedAt(LocalDateTime.of(2026, 12, 8, 10, 0))
            .build();
    when(updateIssueCommandService.execute(any())).thenReturn(issueId);
    when(issueQueryService.findById(issueId)).thenReturn(Optional.of(issue));

    MvcResult result = put("843", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"title\":\"新課題名\"")
        .contains("\"status\":\"RESOLVED\"")
        .contains("\"reporter\":\"山田 花子\"");
    ArgumentCaptor<UpdateIssueCommand> captor = ArgumentCaptor.forClass(UpdateIssueCommand.class);
    verify(updateIssueCommandService).execute(captor.capture());
    UpdateIssueCommand command = captor.getValue();
    assertThat(command.getIssueId()).isEqualTo(issueId);
    assertThat(command.getTitle()).isEqualTo("新課題名");
    assertThat(command.getBackground()).isEqualTo("新背景");
    assertThat(command.getImpact()).isEqualTo("新影響");
    assertThat(command.getStatus()).isEqualTo(IssueStatus.RESOLVED);
  }

  @Test
  @DisplayName("更新で課題名が空のとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestWhenTitleIsBlank() throws Exception {
    MvcResult result =
        put("843", VALID_UPDATE_BODY.replace("\"title\":\"新課題名\"", "\"title\":\"\""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(updateIssueCommandService);
  }

  @Test
  @DisplayName("更新で課題名が最大文字数を超えるとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestWhenTitleIsTooLong() throws Exception {
    String tooLong = "あ".repeat(Issue.TITLE_MAX_LENGTH + 1);
    MvcResult result =
        put(
            "843",
            VALID_UPDATE_BODY.replace("\"title\":\"新課題名\"", "\"title\":\"" + tooLong + "\""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(updateIssueCommandService);
  }

  @Test
  @DisplayName("更新で状態が未指定のとき、400となりコマンドは実行されない")
  void shouldReturnBadRequestWhenStatusIsMissing() throws Exception {
    MvcResult result = put("843", VALID_UPDATE_BODY.replace(",\"status\":\"RESOLVED\"", ""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    verifyNoInteractions(updateIssueCommandService);
  }

  @Test
  @DisplayName("コマンドがIllegalArgumentExceptionを投げたとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnIllegalArgument() throws Exception {
    when(updateIssueCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Issue title must not be empty"));

    MvcResult result = put("843", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("更新対象の課題が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenIssueMissing() throws Exception {
    when(updateIssueCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Issue not found: 843"));

    MvcResult result = put("843", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("許されない状態遷移のとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnIllegalTransition() throws Exception {
    when(updateIssueCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Issue status cannot change from NEW to RESOLVED"));

    MvcResult result = put("843", VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }
}
