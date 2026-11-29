package undecided.apigateway.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * JWTトークン有効期間バリデータのテストです。
 *
 * <p>REQ-00024: アクセストークンの有効期間（exp - iat）が15分以内であることを検証します。
 */
@Tag("small")
@DisplayName("JWTトークン有効期間バリデータ (REQ-00024)")
class JwtTokenLifetimeValidatorTest {

  private static final Instant ISSUED_AT = Instant.parse("2026-11-29T00:00:00Z");

  private final JwtTokenLifetimeValidator validator = new JwtTokenLifetimeValidator();

  private static Jwt jwt(Instant issuedAt, Instant expiresAt) {
    Jwt.Builder builder =
        Jwt.withTokenValue("token").header("alg", "RS256").subject("employee-1");
    if (issuedAt != null) {
      builder.issuedAt(issuedAt);
    }
    if (expiresAt != null) {
      builder.expiresAt(expiresAt);
    }
    return builder.build();
  }

  @Test
  @DisplayName("有効期間が15分ちょうどのとき、検証が成功する")
  void exactlyFifteenMinutesSucceeds() {
    OAuth2TokenValidatorResult result =
        validator.validate(jwt(ISSUED_AT, ISSUED_AT.plusSeconds(15 * 60)));

    assertThat(result.hasErrors()).isFalse();
  }

  @Test
  @DisplayName("有効期間が15分未満のとき、検証が成功する")
  void shorterThanFifteenMinutesSucceeds() {
    OAuth2TokenValidatorResult result =
        validator.validate(jwt(ISSUED_AT, ISSUED_AT.plusSeconds(5 * 60)));

    assertThat(result.hasErrors()).isFalse();
  }

  @Test
  @DisplayName("有効期間が15分を超えるとき、検証が失敗する")
  void longerThanFifteenMinutesFails() {
    OAuth2TokenValidatorResult result =
        validator.validate(jwt(ISSUED_AT, ISSUED_AT.plusSeconds(15 * 60 + 1)));

    assertThat(result.hasErrors()).isTrue();
  }

  @Test
  @DisplayName("iatクレームが無いとき、検証が失敗する")
  void missingIssuedAtFails() {
    OAuth2TokenValidatorResult result =
        validator.validate(jwt(null, ISSUED_AT.plusSeconds(5 * 60)));

    assertThat(result.hasErrors()).isTrue();
  }

  @Test
  @DisplayName("expクレームが無いとき、検証が失敗する")
  void missingExpiresAtFails() {
    OAuth2TokenValidatorResult result = validator.validate(jwt(ISSUED_AT, null));

    assertThat(result.hasErrors()).isTrue();
  }
}
