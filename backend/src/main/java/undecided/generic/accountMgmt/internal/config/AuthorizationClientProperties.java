package undecided.generic.accountMgmt.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * authorization サービスの内部向けAPIを呼ぶための、サービス間認証（client credentials）の設定。
 *
 * <p>Issue #1252: authorization サービスの /api/auth/users/** は、client credentials で取得した専用スコープ付きの
 * アクセストークンを要求する。
 *
 * @param tokenUri authorization サービスのトークンエンドポイント
 * @param clientId 内部クライアントのクライアントID
 * @param clientSecret 内部クライアントのクライアントシークレット
 * @param scope 要求するスコープ
 */
@ConfigurationProperties("account-management.authorization-client")
record AuthorizationClientProperties(
    String tokenUri, String clientId, String clientSecret, String scope) {}
