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
