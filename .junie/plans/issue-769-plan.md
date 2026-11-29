# Issue #769 実装計画（REQ-00024 トークン有効期間の検証）

## 状況

- 親 Issue #229 の確認で、REQ-00024（リソースサーバーは iat と exp の差を検証し、アクセストークンの有効期間が15分以内であることを確認する）だけが未実装だったためサブ Issue 化した
- 認可サーバーは有効期間15分のトークンを発行しているが、api-gateway（リソースサーバー）側に exp - iat の検証が無い
- api-gateway は Spring Cloud Gateway の WebMVC 版（サーブレットスタック）。JWT 検証は Spring Boot の自動構成 JwtDecoder に委ねている

## 方針

- `JwtTokenLifetimeValidator`（OAuth2TokenValidator<Jwt> の実装）を新規作成し、exp - iat が15分を超えるトークンと、iat / exp が無いトークンを拒否する
- SecurityConfig に JwtDecoder Bean を明示し、標準検証（JwtValidators.createDefaultWithIssuer：署名はデコーダ側、iss・exp・nbf の検証）と有効期間バリデータを DelegatingOAuth2TokenValidator で合成する
- SecurityConfig の Javadoc に REQ-00024 を追記する

## テストリスト（JwtTokenLifetimeValidatorTest、small）

- 有効期間が15分ちょうどのとき、検証が成功する
- 有効期間が15分未満のとき、検証が成功する
- 有効期間が15分を超えるとき、検証が失敗する
- iat クレームが無いとき、検証が失敗する
- exp クレームが無いとき、検証が失敗する
