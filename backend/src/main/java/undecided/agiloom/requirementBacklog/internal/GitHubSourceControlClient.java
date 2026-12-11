package undecided.agiloom.requirementBacklog.internal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;

/**
 * ES-03（GitHub）からコミット・ブランチ・プルリクエストの一覧を取得するクライアント（UC-BL-025、Issue #1131）。
 *
 * <p>HTTP エラーや通信エラーは {@link SourceControlExternalException} に包んで投げます。タイトルは関連付けの
 * 上限（{@link BacklogItemSourceControlLink#TITLE_MAX_LENGTH}）に合わせて切り詰めます。
 */
class GitHubSourceControlClient {

  private final RestClient restClient;

  GitHubSourceControlClient(RestClient restClient) {
    this.restClient = restClient;
  }

  /**
   * 指定した種別の一覧を関連付け候補として取得します。
   *
   * @param owner リポジトリのオーナー
   * @param repository リポジトリ名
   * @param accessToken アクセストークン。null や空白の場合は未認証で取得します
   * @param linkType 種別
   * @return 関連付け候補の一覧
   */
  List<SourceControlCandidate> listCandidates(
      String owner, String repository, @Nullable String accessToken, SourceControlLinkType linkType) {
    return switch (linkType) {
      case COMMIT -> listCommits(owner, repository, accessToken);
      case BRANCH -> listBranches(owner, repository, accessToken);
      case PULL_REQUEST -> listPullRequests(owner, repository, accessToken);
    };
  }

  private List<SourceControlCandidate> listCommits(
      String owner, String repository, @Nullable String accessToken) {
    List<GitHubCommit> commits =
        getList(
            "/repos/{owner}/{repo}/commits?per_page=30",
            owner,
            repository,
            accessToken,
            new ParameterizedTypeReference<>() {});
    return commits.stream()
        .map(
            commit ->
                new SourceControlCandidate(
                    SourceControlLinkType.COMMIT,
                    commit.sha(),
                    truncateTitle(firstLine(commit.commit() == null ? null : commit.commit().message())),
                    commit.htmlUrl()))
        .toList();
  }

  private List<SourceControlCandidate> listBranches(
      String owner, String repository, @Nullable String accessToken) {
    List<GitHubBranch> branches =
        getList(
            "/repos/{owner}/{repo}/branches?per_page=100",
            owner,
            repository,
            accessToken,
            new ParameterizedTypeReference<>() {});
    return branches.stream()
        .map(
            branch ->
                new SourceControlCandidate(
                    SourceControlLinkType.BRANCH, branch.name(), truncateTitle(branch.name()), null))
        .toList();
  }

  private List<SourceControlCandidate> listPullRequests(
      String owner, String repository, @Nullable String accessToken) {
    List<GitHubPullRequest> pullRequests =
        getList(
            "/repos/{owner}/{repo}/pulls?state=all&per_page=30&sort=updated&direction=desc",
            owner,
            repository,
            accessToken,
            new ParameterizedTypeReference<>() {});
    return pullRequests.stream()
        .map(
            pullRequest ->
                new SourceControlCandidate(
                    SourceControlLinkType.PULL_REQUEST,
                    String.valueOf(pullRequest.number()),
                    truncateTitle(pullRequest.title()),
                    pullRequest.htmlUrl()))
        .toList();
  }

  private <T> List<T> getList(
      String uri,
      String owner,
      String repository,
      @Nullable String accessToken,
      ParameterizedTypeReference<List<T>> type) {
    try {
      List<T> body =
          restClient
              .get()
              .uri(uri, owner, repository)
              .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
              .header("X-GitHub-Api-Version", "2022-11-28")
              .headers(
                  headers -> {
                    if (accessToken != null && !accessToken.isBlank()) {
                      headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
                    }
                  })
              .retrieve()
              .body(type);
      return body == null ? List.of() : body;
    } catch (RestClientResponseException ex) {
      throw new SourceControlExternalException(
          "GitHub API error: " + ex.getStatusCode(), ex);
    } catch (RestClientException ex) {
      throw new SourceControlExternalException("GitHub API connection failed", ex);
    }
  }

  private static @Nullable String firstLine(@Nullable String message) {
    if (message == null) {
      return null;
    }
    return message.lines().findFirst().orElse("");
  }

  private static @Nullable String truncateTitle(@Nullable String title) {
    if (title == null || title.length() <= BacklogItemSourceControlLink.TITLE_MAX_LENGTH) {
      return title;
    }
    return title.substring(0, BacklogItemSourceControlLink.TITLE_MAX_LENGTH);
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record GitHubCommit(String sha, @JsonProperty("html_url") String htmlUrl, Commit commit) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Commit(String message) {}
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record GitHubBranch(String name) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record GitHubPullRequest(long number, String title, @JsonProperty("html_url") String htmlUrl) {}
}
