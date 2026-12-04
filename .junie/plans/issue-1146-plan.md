# Issue #1146 authorization・api-gateway モジュールに NullAway を導入する

親 Issue: #1112（NullAway 導入）。#1142〜#1145 と違い、対象は backend ではなく独立モジュールの authorization（31ファイル）と api-gateway（11ファイル）。両モジュールには Error Prone / NullAway の設定自体が無い。

## 受け入れ条件（Issue より）
- 両モジュールで NullAway がコンパイル時に有効で、意図的な違反がエラーになる
- 適用範囲（対象パッケージ）が明記されている
- 対象範囲の全パッケージに @NullMarked（package-info）を付ける
- 対象モジュールの compileJava が NullAway エラーなしで通る
- backend small テスト全体がパスする（既存の振る舞いを変えない）

## 方針
- backend/build.gradle.kts の設定をそのまま横展開する: net.ltgt.errorprone 4.1.0 プラグイン、options.errorprone で disableAllChecks + error("NullAway")、引数は -XepExcludedPaths（test 除外）・OnlyNullMarked=true・JSpecifyMode=true。errorprone 依存（error_prone_core 2.43.0 / nullaway 0.12.13）と jspecify 1.0.1 の implementation 依存も追加する。ltgt の nullaway プラグインは使わない（#1112 の実証どおり重大度が打ち消されるため）
- @NullMarked は両モジュールの main ソースの全パッケージへ付ける
- 違反の解消は #1142〜#1145 の前例どおり: スキーマ・契約に合わせて @Nullable、JPA エンティティは理由コメント付き @SuppressWarnings、振る舞いを変える修正は独断で決めず相談する
- 単一エンティティ finder があれば戻り値の null 契約を先に確認する（#1143 の教訓）。package-info 追加後は各モジュールのテストで Hibernate 起動を確認する（#1144 の教訓）

## 手順
1. 両モジュールのパッケージ構成・既存 package-info・リポジトリ／エンティティを調査する
2. 両 build.gradle.kts へ設定を横展開し、コンパイルが通ることを確認する
3. package-info を全パッケージへ付け、違反を解消する
4. 意図的違反プローブで NullAway がエラーになることを確認する
5. 両モジュールのテストと backend small を実行する

## 結果（2026-12-04）

- 設定の横展開: 両モジュールの build.gradle.kts へ backend と同一の Error Prone / NullAway 設定を追加（net.ltgt.errorprone 4.1.0、disableAllChecks + error("NullAway")、OnlyNullMarked / JSpecifyMode、test パス除外）。errorprone 依存（error_prone_core 2.43.0 / nullaway 0.12.13）と jspecify 1.0.1 も追加
- 適用範囲: authorization の全10パッケージと api-gateway の全4パッケージ（main ソース）に @NullMarked を付けた。例外なし
- 事前確認: authorization のカスタム finder は全て Optional / boolean 戻り値で、#1143 型の単一エンティティ finder は無し
- NullAway エラー解消: 43件（全て authorization、api-gateway は0件）
  - AuthenticationService.authenticate は Javadoc どおり認証失敗時に null を返す契約のため、インターフェースと実装の戻り値へ @Nullable を付けた
  - AuthResponse は null が実際に渡る username / message / employeeId へ @Nullable。リクエスト DTO 6件は Jackson が setter で設定するためクラス単位の @SuppressWarnings で対応
  - User エンティティは @Column の nullable と突き合わせ firstName / lastName / initials / updatedAt / lastLoginAt / employeeId へ @Nullable、getEmployeeIdAsString の戻り値も @Nullable（Javadoc どおり）
  - EncryptedStringConverter は JPA コンバーターの契約どおり両メソッドの戻り値へ @Nullable、static な stringEncryptor は @Autowired コンストラクタで設定されるためフィールド単位の @SuppressWarnings
  - V3__encrypt_user_names は encryptIfPlaintext / createEncryptor の戻り値と引数へ @Nullable（呼び出し側は null チェック済み）
  - @Value フィールド（AuthorizationApplication 2件、OAuth2AuthorizationServerConfig 4件）はフィールド単位の @SuppressWarnings
  - OAuth2AuthorizationServerConfig の tokenCustomizer は context.getPrincipal()（@Nullable 契約）を Objects.requireNonNull で受けてから使用した（従来も null なら NPE になっていた箇所で挙動は同じ）
- 検証（実測）
  - 両モジュールの compileJava が NullAway エラーなしで成功
  - 意図的違反プローブ（両モジュールに return null のクラスを一時追加）で両モジュールとも NullAway エラーになることを確認し、除去後に再び成功
  - authorization small: 30件／失敗0、medium: 37件／失敗0（package-info 追加による Hibernate 起動問題なし）
  - api-gateway small: 38件／失敗0
  - backend small: 2746件／失敗0／スキップ1（本 Issue の変更対象外だが受け入れ条件のため確認）
