package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;

@Tag("small")
@DisplayName("GitHub ソース管理クライアント（UC-BL-025、#1131）")
class GitHubSourceControlClientTest {

  private MockRestServiceServer server;
  private GitHubSourceControlClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("https://api.github.com");
    server = MockRestServiceServer.bindTo(builder).build();
    client = new GitHubSourceControlClient(builder.build());
  }

  @Test
  @DisplayName("GitHub クライアントがコミット応答を変換したとき、識別子はSHA、タイトルはメッセージの先頭行、URLは html_url になる")
  void shouldConvertCommits() {
    server
        .expect(requestTo("https://api.github.com/repos/o/r/commits?per_page=30"))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
        .andRespond(
            withSuccess(
                "[{\"sha\":\"abc123\",\"html_url\":\"https://github.com/o/r/commit/abc123\","
                    + "\"commit\":{\"message\":\"feat: 追加\\n\\n本文\"}}]",
                MediaType.APPLICATION_JSON));

    List<SourceControlCandidate> candidates =
        client.listCandidates("o", "r", "token-1", SourceControlLinkType.COMMIT);

    server.verify();
    assertThat(candidates).hasSize(1);
    SourceControlCandidate candidate = candidates.get(0);
    assertThat(candidate.linkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(candidate.identifier()).isEqualTo("abc123");
    assertThat(candidate.title()).isEqualTo("feat: 追加");
    assertThat(candidate.url()).isEqualTo("https://github.com/o/r/commit/abc123");
  }

  @Test
  @DisplayName("GitHub クライアントがブランチ応答を変換したとき、識別子とタイトルはブランチ名になる")
  void shouldConvertBranches() {
    server
        .expect(requestTo("https://api.github.com/repos/o/r/branches?per_page=100"))
        .andRespond(
            withSuccess(
                "[{\"name\":\"main\"},{\"name\":\"feature/1\"}]", MediaType.APPLICATION_JSON));

    List<SourceControlCandidate> candidates =
        client.listCandidates("o", "r", null, SourceControlLinkType.BRANCH);

    server.verify();
    assertThat(candidates).hasSize(2);
    assertThat(candidates.get(0).identifier()).isEqualTo("main");
    assertThat(candidates.get(0).title()).isEqualTo("main");
    assertThat(candidates.get(0).url()).isNull();
    assertThat(candidates.get(1).identifier()).isEqualTo("feature/1");
  }

  @Test
  @DisplayName("GitHub クライアントがプルリクエスト応答を変換したとき、識別子はPR番号、タイトルはPRタイトルになる")
  void shouldConvertPullRequests() {
    server
        .expect(
            requestTo(
                "https://api.github.com/repos/o/r/pulls?state=all&per_page=30&sort=updated&direction=desc"))
        .andRespond(
            withSuccess(
                "[{\"number\":42,\"title\":\"feat: 追加\","
                    + "\"html_url\":\"https://github.com/o/r/pull/42\"}]",
                MediaType.APPLICATION_JSON));

    List<SourceControlCandidate> candidates =
        client.listCandidates("o", "r", null, SourceControlLinkType.PULL_REQUEST);

    server.verify();
    assertThat(candidates).hasSize(1);
    assertThat(candidates.get(0).identifier()).isEqualTo("42");
    assertThat(candidates.get(0).title()).isEqualTo("feat: 追加");
    assertThat(candidates.get(0).url()).isEqualTo("https://github.com/o/r/pull/42");
  }

  @Test
  @DisplayName("タイトルが200文字を超えるとき、GitHub クライアントは200文字に切り詰める")
  void shouldTruncateLongTitle() {
    String longFirstLine = "a".repeat(250);
    server
        .expect(requestTo("https://api.github.com/repos/o/r/commits?per_page=30"))
        .andRespond(
            withSuccess(
                "[{\"sha\":\"abc123\",\"html_url\":\"https://github.com/o/r/commit/abc123\","
                    + "\"commit\":{\"message\":\""
                    + longFirstLine
                    + "\"}}]",
                MediaType.APPLICATION_JSON));

    List<SourceControlCandidate> candidates =
        client.listCandidates("o", "r", null, SourceControlLinkType.COMMIT);

    server.verify();
    assertThat(candidates.get(0).title()).hasSize(200);
  }

  @Test
  @DisplayName("GitHub API が401を返したとき、GitHub クライアントは外部システム例外を投げる")
  void shouldThrowExternalExceptionOnUnauthorized() {
    server
        .expect(requestTo("https://api.github.com/repos/o/r/commits?per_page=30"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

    assertThatThrownBy(() -> client.listCandidates("o", "r", "bad-token", SourceControlLinkType.COMMIT))
        .isInstanceOf(SourceControlExternalException.class);
    server.verify();
  }
}
