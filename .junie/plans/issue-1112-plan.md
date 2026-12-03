# Issue #1112 実装計画: NullAway（JSpecify @NullMarked + Error Prone）を導入する

## 目的・受け入れ条件（Issue本文より）
- NullAway がコンパイル時に有効で、null 不整合がエラーになること
- 適用範囲（対象パッケージ）が明記されていること
- 進め方: パッケージに @NullMarked を付け、段階的に適用範囲を広げる。既存コードの警告・エラーは検出結果を見て切り分け、対応方針を本 Issue で整理する

## 現状（2026-12-03 実測）
- backend/build.gradle.kts に Error Prone プラグイン 4.1.0＋NullAway プラグイン 3.3.0（NullAway 0.12.13、Error Prone core 2.43.0）が設定済み
  - `error("NullAway")`、他の Error Prone チェックは全て無効、テストソースは除外（-XepExcludedPaths）
  - `nullaway { onlyNullMarked = true; jspecifyMode = true }`、JSpecify 1.0.1 は実装依存にあり
  - つまり「有効化」自体は済んでおり、残りは @NullMarked の適用範囲の拡大と切り分け
- @NullMarked の適用済みは6パッケージのみ: undecided.config.batch、undecided.config.infrastructure.database、undecided.config.infrastructure.security、undecided.supporting.snowflake、undecided.supporting.snowflake.config、undecided.supporting.snowflake.internal
- 対象外: backend の残り全パッケージ（agiloom 431ファイル、association 176、generic 156、jobmanagement 36、supporting の snowflake 以外、config の残り、notification 24）。authorization（31ファイル）と api-gateway（11ファイル）には NullAway 設定自体がない

## 検証リスト
- 適用済みパッケージに意図的な null 違反（一時クラス）を入れたとき、compileJava が NullAway エラーで失敗すること（確認後に一時クラスは削除）
- 本 Issue で適用した範囲について、compileJava が成功すること
- backend small 全体が成功すること（develop 時点 2743件／失敗0／スキップ1）

## 進め方
1. 意図的違反で「エラーになる」ことを実証する（受け入れ条件1の証跡）
2. エリア単位（config＋supporting → notification → jobmanagement → generic → association → agiloom）で @NullMarked を仮適用して compileJava を実行し、違反件数を実測する
3. 違反が無い／少ないエリアはそのまま適用し、少ない違反は本 Issue で直す（@Nullable の付与や null 処理の是正など最小限）
4. 違反が多いエリアは適用を見送り、解消作業をサブIssueに切り出す（#1111 の切り分けと同型）。authorization／api-gateway への設定追加も範囲が別物のためサブIssueで扱うか判断する
5. 最終的な適用範囲を本計画と PR 本文に明記する（受け入れ条件2）

## Tidy First の扱い
対象は package-info への @NullMarked 追加と、検出された null 不整合の最小修正のみ。既存コードの再編はしない。

## 見込み
約3時間（2026-12-03 13:40 開始、〜16:45）
