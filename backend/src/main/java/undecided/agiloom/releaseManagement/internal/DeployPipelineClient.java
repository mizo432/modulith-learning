package undecided.agiloom.releaseManagement.internal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.agiloom.releaseManagement.spi.DeployResultStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ES-04（CI/CD パイプライン）にデプロイを依頼し、その結果を取得するクライアント（UC-AD-007 基本フロー4〜5、制約1・2）。
 *
 * <p>ES-04 の製品と API は RDRA に定義されていないため、次の汎用契約を仮定する（docs/plans/issue-780-plan.md D8）。
 * {@code POST /deployments} に {@code {releasePlanId, environment, version, rollbackProcedure}} を送り、
 * {@code {status, errorMessage}} を受け取る。状態は {@link DeployResultStatus} のコード値とする。ID は JSON では文字列で送る。
 *
 * <p>非 2xx 応答・通信失敗・不正な応答（本文なし、status なし、定義外の値）は {@link DeployPipelineException} に包んで投げる。
 * 例外メッセージにアクセストークンは含めない。
 */
class DeployPipelineClient {

  private final RestClient restClient;
  private final @Nullable String accessToken;

  /**
   * @param restClient ES-04 のベース URL を設定した RestClient
   * @param accessToken ES-04 への接続に使うアクセストークン（UC 制約2）。null や空白の場合は認証ヘッダーを送らない
   */
  DeployPipelineClient(RestClient restClient, @Nullable String accessToken) {
    this.restClient = restClient;
    this.accessToken = accessToken;
  }

  /**
   * デプロイを依頼し、結果を返す。エラーメッセージは、空白だけなら未設定（null）にし、記録できる最大文字数に切り詰める。
   *
   * @throws DeployPipelineException ES-04 への接続や応答に失敗した場合
   */
  DeployPipelineResult deploy(
      SnowflakeId releasePlanId,
      String environment,
      String deployVersion,
      @Nullable String rollbackProcedure) {
    DeployPayload payload;
    try {
      payload =
          restClient
              .post()
              .uri("/deployments")
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .headers(
                  headers -> {
                    if (accessToken != null && !accessToken.isBlank()) {
                      headers.setBearerAuth(accessToken);
                    }
                  })
              .body(
                  new DeployRequestBody(
                      ResponseIds.of(releasePlanId), environment, deployVersion, rollbackProcedure))
              .retrieve()
              .body(DeployPayload.class);
    } catch (RestClientResponseException ex) {
      throw new DeployPipelineException("ES-04 API error: " + ex.getStatusCode(), ex);
    } catch (RestClientException ex) {
      throw new DeployPipelineException("ES-04 API connection failed", ex);
    }
    if (payload == null) {
      throw new DeployPipelineException("ES-04 API returned no body");
    }
    String status = payload.status();
    if (status == null) {
      throw new DeployPipelineException("ES-04 API returned no status");
    }
    return new DeployPipelineResult(toStatus(status), normalizedErrorMessage(payload.errorMessage()));
  }

  private static DeployResultStatus toStatus(String code) {
    try {
      return DeployResultStatus.valueOf(code);
    } catch (IllegalArgumentException ex) {
      throw new DeployPipelineException("ES-04 API returned an undefined status: " + code, ex);
    }
  }

  /** 外部の応答のエラーメッセージを、記録できる形にそろえる（空白だけなら null、最大文字数を超える部分は切り捨てる）。 */
  private static @Nullable String normalizedErrorMessage(@Nullable String errorMessage) {
    if (errorMessage == null || errorMessage.isBlank()) {
      return null;
    }
    if (errorMessage.length() > DeployResult.ERROR_MESSAGE_MAX_LENGTH) {
      return errorMessage.substring(0, DeployResult.ERROR_MESSAGE_MAX_LENGTH);
    }
    return errorMessage;
  }

  /** ES-04 に送る依頼の本文。 */
  record DeployRequestBody(
      String releasePlanId,
      String environment,
      String version,
      @Nullable String rollbackProcedure) {}

  /** ES-04 の応答本文。状態は検証前の文字列として受け取る。 */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record DeployPayload(@Nullable String status, @Nullable String errorMessage) {}
}
