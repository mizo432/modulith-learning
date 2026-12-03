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

## 結果（2026-12-03）
- @NullMarked 適用で NullAway エラー62件（Issue の実測どおり）を確認し、全件を解消した
- エンティティ（JobExecution／JobDefinition／UserPermission）: DB スキーマ（@Column の nullable）に基づき nullable なフィールドへ @Nullable を付け、初期化の静的検証ができない点は #1112 の notification の前例どおり理由コメント付き @SuppressWarnings("NullAway") をクラスに付けた
- DTO（JobExecutionDTO／JobDefinitionDTO）: 実際に null が入り得るフィールドへ @Nullable（未設定のままになる parameters／actorEmployeeId、未実行時の startedAt 等）。生成直後の未初期化は setter 経由の設定のため静的検証できず、理由コメント付きでクラスに @SuppressWarnings を付けた
- 値オブジェクト（ExecutionId／JobCode／JobVersion／ParameterSpec／ExecutionConstraint）と JobAdminEmployeeSubset: Lombok の @NoArgsConstructor を、理由コメント付き @SuppressWarnings を付けた明示の protected コンストラクタに置き換えた。ExecutionConstraint のフィールドと引数は実際に null を許すため @Nullable にした
- コマンドサービス側の呼び出し（残り7件）は、例外の種類とメッセージを変えない形で解消した: RegisterJobDefinitionCommandService は version／parameterSpec の null チェックを VO ファクトリと同じ IllegalArgumentException で明示。StartJobCommandService は requireAdmin が検証済みの actorEmployeeId を返す形にし、parseParameters の引数を @Nullable にした（どちらも null を処理する既存実装に合わせた）
- 検証（実測）: :backend:compileJava が NullAway エラーなしで成功。backend small 2746件／失敗0／スキップ1。jobmanagement 配下に medium テストは存在しない（--tests フィルタで該当なし）
