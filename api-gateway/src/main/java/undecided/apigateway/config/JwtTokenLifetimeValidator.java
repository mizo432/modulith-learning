package undecided.apigateway.config;

import java.time.Duration;
import java.time.Instant;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * アクセストークンの有効期間を検証するバリデータです。
 *
 * <p>REQ-00024: リソースサーバーはJWTの発行時刻 (iatクレーム) と有効期限 (expクレーム) の差を検証し、
 * アクセストークンの有効期間が15分以内であることを確認すること。
 *
 * <p>iat または exp が無いトークンは、有効期間を確認できないため拒否します。
 */
public class JwtTokenLifetimeValidator implements OAuth2TokenValidator<Jwt> {

  /** アクセストークンの有効期間の上限です。 */
  static final Duration MAX_TOKEN_LIFETIME = Duration.ofMinutes(15);

  private static final OAuth2Error MISSING_CLAIM_ERROR =
      new OAuth2Error(
          "invalid_token", "アクセストークンにiatクレームまたはexpクレームがありません", null);

  private static final OAuth2Error LIFETIME_EXCEEDED_ERROR =
      new OAuth2Error("invalid_token", "アクセストークンの有効期間が15分を超えています", null);

  @Override
  public OAuth2TokenValidatorResult validate(Jwt jwt) {
    Instant issuedAt = jwt.getIssuedAt();
    Instant expiresAt = jwt.getExpiresAt();
    if (issuedAt == null || expiresAt == null) {
      return OAuth2TokenValidatorResult.failure(MISSING_CLAIM_ERROR);
    }
    if (Duration.between(issuedAt, expiresAt).compareTo(MAX_TOKEN_LIFETIME) > 0) {
      return OAuth2TokenValidatorResult.failure(LIFETIME_EXCEEDED_ERROR);
    }
    return OAuth2TokenValidatorResult.success();
  }
}
