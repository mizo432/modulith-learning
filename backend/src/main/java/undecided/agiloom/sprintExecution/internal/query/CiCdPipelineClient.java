package undecided.agiloom.sprintExecution.internal.query;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import undecided.agiloom.sprintExecution.spi.PipelineStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ES-04（CI/CD パイプライン）から Sprint Backlog 項目のビルド・デプロイ状況を取得するクライアント（UC-SP-019、Issue #1076）。
 *
 * <p>ES-04 の製品と API は RDRA に定義されていないため、次の汎用契約を仮定する（計画書の確認事項）。
 * {@code GET /sprint-backlog-items/{id}/build-deploy-status} が
 * {@code {buildStatus, buildUrl, deployStatus, deployUrl}} を返し、状況は {@link PipelineStatus} のコード値とする。
 *
 * <p>非 2xx 応答・通信失敗・不正な応答（本文なし、buildStatus なし、定義外の値）は {@link CiCdPipelineException}
 * に包んで投げる。例外メッセージにアクセストークンは含めない。
 */
class CiCdPipelineClient {

  private final RestClient restClient;
  private final @Nullable String accessToken;

  /**
   * @param restClient ES-04 のベース URL を設定した RestClient
   * @param accessToken ES-04 への接続に使うアクセストークン。null や空白の場合は認証ヘッダーを送らない
   */
  CiCdPipelineClient(RestClient restClient, @Nullable String accessToken) {
    this.restClient = restClient;
    this.accessToken = accessToken;
  }

  /**
   * 指定した Sprint Backlog 項目のビルド・デプロイ状況を取得する。
   *
   * @throws CiCdPipelineException ES-04 への接続や応答に失敗した場合
   */
  BuildDeployStatus fetch(SnowflakeId sprintBacklogItemId) {
    PipelineStatusPayload payload;
    try {
      payload =
          restClient
              .get()
              .uri(
                  "/sprint-backlog-items/{id}/build-deploy-status", sprintBacklogItemId.value())
              .accept(MediaType.APPLICATION_JSON)
              .headers(
                  headers -> {
                    if (accessToken != null && !accessToken.isBlank()) {
                      headers.setBearerAuth(accessToken);
                    }
                  })
              .retrieve()
              .body(PipelineStatusPayload.class);
    } catch (RestClientResponseException ex) {
      throw new CiCdPipelineException("ES-04 API error: " + ex.getStatusCode(), ex);
    } catch (RestClientException ex) {
      throw new CiCdPipelineException("ES-04 API connection failed", ex);
    }
    if (payload == null) {
      throw new CiCdPipelineException("ES-04 API returned no body");
    }
    String buildStatus = payload.buildStatus();
    if (buildStatus == null) {
      throw new CiCdPipelineException("ES-04 API returned no buildStatus");
    }
    String deployStatus = payload.deployStatus();
    return new BuildDeployStatus(
        toStatus(buildStatus),
        payload.buildUrl(),
        deployStatus == null ? null : toStatus(deployStatus),
        payload.deployUrl());
  }

  private static PipelineStatus toStatus(String code) {
    try {
      return PipelineStatus.valueOf(code);
    } catch (IllegalArgumentException ex) {
      throw new CiCdPipelineException("ES-04 API returned an undefined status: " + code, ex);
    }
  }

  /** ES-04 の応答本文。状況は検証前の文字列として受け取る。 */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record PipelineStatusPayload(
      @Nullable String buildStatus,
      @Nullable String buildUrl,
      @Nullable String deployStatus,
      @Nullable String deployUrl) {}
}
