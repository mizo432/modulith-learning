# Issue #1142 計画: NullAway @NullMarked を jobmanagement に適用する

## 対象
- undecided/jobmanagement 配下の全パッケージ（jobdefinition／jobexecution／permissionmanagement の internal・spi）
- 36ファイル。#1112 の仮適用時の実測では NullAway エラー62件（spi のエンティティ・DTO に集中）

## 方針（Issue の対応方針どおり）
- エンティティ・DTO の各フィールドは DB スキーマ（Flyway）とライフサイクルで null 可否を決め、nullable なものに @Nullable を付ける
- 値オブジェクトのコンストラクタ初期化エラーは個別に解消する
- JPA エンティティ等で静的検証できない場合は、理由コメント付きで @SuppressWarnings("NullAway") をクラス単位で検討する（#1112 の notification の例を参照）
- 振る舞いを変える修正が必要な場合は本 Issue で判断せず、ユーザーに相談する

## 手順
1. 全パッケージに @NullMarked の package-info を付ける（既存の package-info には注釈を追加）
2. :backend:compileJava で NullAway エラーを集め、ファイル単位で解消する
3. backend small テスト全体で検証する

## 受け入れ条件（Issue より）
- 対象範囲の全パッケージに @NullMarked（package-info）
- :backend:compileJava が NullAway エラーなしで通る
- backend small テスト全体がパスする
