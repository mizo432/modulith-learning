package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.productDiscovery.internal.query.IssueQueryService;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("IssueQueryControllerのテスト")
class IssueQueryControllerTest {

  @Mock private IssueQueryService issueQueryService;

  private MockMvcTester mvc;

  @BeforeEach
  void setUp() {
    IssueQueryController controller =
        new IssueQueryController(issueQueryService, new IssueResponseConverter());
    mvc =
        MockMvcTester.create(
            MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new IssueExceptionHandler())
                .build());
  }

  private Issue issue(long id, String title, IssueStatus status) {
    return Issue.builder()
        .id(SnowflakeId.of(id))
        .title(title)
        .background("背景")
        .impact("影響")
        .reporter("山田太郎")
        .status(status)
        .createdAt(LocalDateTime.of(2026, 12, 8, 10, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 8, 10, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定して参照したとき、200で課題の詳細が返る")
  void shouldReturnIssue() {
    when(issueQueryService.findById(SnowflakeId.of(1L)))
        .thenReturn(Optional.of(issue(1L, "手戻りが多い", IssueStatus.NEW)));

    var result = mvc.get().uri("/api/v1/issues/1").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("手戻りが多い");
    assertThat(result).bodyJson().extractingPath("$.background").isEqualTo("背景");
    assertThat(result).bodyJson().extractingPath("$.impact").isEqualTo("影響");
    assertThat(result).bodyJson().extractingPath("$.reporter").isEqualTo("山田太郎");
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("NEW");
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenIssueMissing() {
    when(issueQueryService.findById(SnowflakeId.of(2L))).thenReturn(Optional.empty());

    var result = mvc.get().uri("/api/v1/issues/2").exchange();

    assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(404);
  }

  @Test
  @DisplayName("数値でないIDを参照したとき、400が返る")
  void shouldReturnBadRequestWhenIdIsNotNumeric() {
    assertThat(mvc.get().uri("/api/v1/issues/abc").exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、クエリサービスの並びのまま全件が返る")
  void shouldReturnAllIssues() {
    when(issueQueryService.search(null))
        .thenReturn(
            List.of(
                issue(2L, "課題B", IssueStatus.INVESTIGATING), issue(1L, "課題A", IssueStatus.NEW)));

    var result = mvc.get().uri("/api/v1/issues").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(2);
    assertThat(result).bodyJson().extractingPath("$[0].title").isEqualTo("課題B");
    assertThat(result).bodyJson().extractingPath("$[1].title").isEqualTo("課題A");
  }

  @Test
  @DisplayName("状態で絞り込んだとき、条件がクエリサービスに渡される")
  void shouldSearchByStatus() {
    when(issueQueryService.search(IssueStatus.RESOLVED))
        .thenReturn(List.of(issue(1L, "課題A", IssueStatus.RESOLVED)));

    var result = mvc.get().uri("/api/v1/issues").param("status", "RESOLVED").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(1);
    assertThat(result).bodyJson().extractingPath("$[0].status").isEqualTo("RESOLVED");
  }

  @Test
  @DisplayName("未定義の状態で絞り込んだとき、400が返る")
  void shouldReturnBadRequestWhenStatusIsUnknown() {
    assertThat(mvc.get().uri("/api/v1/issues").param("status", "UNKNOWN").exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);
  }
}
