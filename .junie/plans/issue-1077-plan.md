# Issue #1077 UC-SP-020 Urgentタスクを登録する 実装計画

## Tidy First（振る舞いを変えない整理、3回。テストより先に行う）

各整理の後に、既存の small テストを変更せずに実行して全件成功を確認する。例外の型・メッセージ・HTTP ステータスは変えない。

1. **T1 ID 変換を `Ids` に統一**：`internal/presentation/IncrementConfirmationCommandController` の `private static idOf` を削除し、呼び出しを既存の `Ids.of` に置き換える（spec「ID 変換は既存の `Ids` ヘルパーを使う」）。
2. **T2 スプリント取得の重複を解消**：`internal/command/SprintBacklogItemLookup.requireActiveSprint` を `Sprints.requireNotDeleted` に委譲する。例外（`EntityNotFoundException`、`Sprint not found: <id>`）は同じ。
3. **T3 テキスト入力検証の共通化**：`ImpedimentInputs`・`DailyScrumInputs`・`SprintGoalInputs` で重複していた「必須・空白のみ不可・最大長」「任意・最大長」の検査を、パッケージプライベートの `internal/command/TextInputs`（`required` / `optional`）にまとめる。メッセージ（`<subject> <name> must not be empty`、`<subject> <name> must be at most <n> characters`）は一字一句同じ。`SprintGoalInputs.checkRelatedItems` の空白検査（`must not be blank`）はそのまま残す。新しい `TaskInputs` もこれを使う。

## 対象

- UC-SP-020「Urgentタスクを登録する」（RDRA: AG-04 スプリント実行、BUC-SP-06、ACT-03（SM）・ACT-04（開発者）、画面 SCR-015）
- 本番障害・セキュリティ脆弱性対応などの Urgent タスクを、User Story に紐づけずに Sprint へ直接登録する

## 前提

- 個別の UC 定義ファイルはない。`ユースケース一覧.md`（UC-SP-020）、`BUC-SP-06 Urgentタスクの管理.md`、`INF-SP-10_タスク_情報属性一覧.md`、`INF-SP-12_タスク種類_情報属性一覧.md` から仕様を確認した
- `2_RDRASpec/項目辞書.md`・`2_RDRASpec/物理データモデル.md` には AG-04 のタスクの定義がない（優先順位1・2の資料に該当記述なし）
- 同じモジュールの障害登録（UC-SP-009、#1067）を手本にする

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → UC・BUC 本文 → EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 資料ごとの記述 | 採用 | 根拠 |
|---|------|----------------|------|------|
| R1 | タスクの所属先 | タスク属性一覧は sprint_backlog_item_id が必須。INF-SP-10 は sprint_id が必須で backlog_item_id は任意。詳細設計は tasks と sprint_tasks の対応表 | Sprint に直接所属（`sprint_id NOT NULL`）。Sprint Backlog項目には従属しない | BUC-SP-06 制約1・2（優先順位3） |
| R2 | 状態 | ステートマシン図_タスクは3状態。INF-SP-10・BUC-SP-06 は4状態（レビュー中を含む） | 4状態。既存の `TaskStatus`（TODO/IN_PROGRESS/IN_REVIEW/DONE）を再利用し、初期状態は TODO | BUC-SP-06「関連状態」、INF-SP-10 の状態遷移表（未着手の遷移元は「-」） |
| R3 | タイトルの最大長 | SCR-015 の画面属性は255、詳細設計の DB は `VARCHAR(200)` | 200（`Task.TITLE_MAX_LENGTH`） | 画面仕様は正本にしない。同モジュールの `Impediment.TITLE_MAX_LENGTH = 200` と同じ |
| R4 | 説明 | INF-SP-10 は任意で長さの規定なし。詳細設計は TEXT | 任意、最大2000（`Task.DESCRIPTION_MAX_LENGTH`） | 正本に規定がないため、同モジュールの `SprintBacklogItem.WORK_DESCRIPTION_MAX_LENGTH = 2000` に合わせる |
| R5 | ID の型 | INF-SP-10 は UUID | Snowflake ID | AGENTS.md の ID 規約 |
| R6 | エンドポイント | 詳細設計の API は `POST /api/v1/tasks` | `POST /api/v1/sprints/{sprintId}/urgent-tasks`、成功時 200 | 同モジュールの登録 API（#1067）に合わせる |

## 設計判断

- `sprint_backlog_items` は拡張せず、新しいエンティティ `Task`（INF-SP-10）とテーブル `undecided_ag.tasks` を作る（情報ER図で別エンティティ。既存の backlog_item_id 必須・依存関係・進捗集計への影響を避ける）
- タスク種類は区分値 `TaskType`（INF-SP-12 の5値、日本語ラベルは enum に持つ、ADR-003）。DB にはコード値のみ
- 登録時に設定しない属性（priority・estimate・actual・backlog_item_id・completed_at）は作らない。設定する UC（UC-SP-021 #1078、UC-SP-023）で追加する
- 登録後に `UrgentTaskRegistered` を発行する（`ImpedimentRegistered` と同じ方式。RDRA に該当 EVT 定義はない。UC-SP-024 #1081 が利用できる）
- アクティビティ（INF-SP-07）は記録しない（要求ソースになく、`ActivityType` にも該当値がない）
- 例外ハンドラは新設せず、SCR-015 の API 用の `SprintBoardExceptionHandler` の `assignableTypes` に追加する
- sprints への FK は張らない（`sprints` がスキーマ未指定で作られているため。障害テーブルと同じ理由）

## 実装内容

- spi：`TaskType`、`Task`（`registerUrgent` で URGENT・TODO を固定、定数 `TITLE_MAX_LENGTH=200`・`DESCRIPTION_MAX_LENGTH=2000`・`TASK_TYPE_MAX_LENGTH=20`・`STATUS_MAX_LENGTH=20`）、`UrgentTaskRegistered`
- internal：`TaskRepository`、`command/RegisterUrgentTaskCommand`・`RegisterUrgentTaskCommandService`・`TaskInputs`、`query/TaskQueryService`、`presentation/RegisterUrgentTaskRequest`・`UrgentTaskResponse`・`UrgentTaskCommandController`
- `SprintBoardExceptionHandler` の `assignableTypes` に `UrgentTaskCommandController` を追加
- マイグレーション：`db/migration/ag/V20261211140000__add_tasks_table.sql`

## テスト（TDD、アサーションは AssertJ のみ）

- small：`spi/TaskTypeTest`、`spi/TaskTest`、`internal/command/RegisterUrgentTaskCommandServiceTest`、`internal/presentation/UrgentTaskCommandControllerTest`
- medium（`@Tag("medium")`、`TestcontainersConfiguration` を Import）：`internal/RegisterUrgentTaskMediumTest`
- 実装前にテストを書き、未実装の型によるコンパイルエラー（Red）を確認してから実装した

## 検証

- `./gradlew :backend:test`（small 全件）
- `./gradlew :backend:mediumTest --tests 'undecided.agiloom.sprintExecution.*'`

## スコープ外

- Urgent タスクの更新・参照・User Story との関連付け（UC-SP-021 #1078、UC-SP-022 #1079、UC-SP-023）
- Sprint Scope Change の記録（INF-SP-13、UC-SP-024 #1081）
- 優先順位・見積もり・担当者の登録
- Sprint の状態（完了・キャンセル）による登録可否（RDRA に規定がなく、既存の登録コマンドも判定していない）
- フロントエンド（SCR-015）、項目辞書・物理データモデルへの追記

## 残課題

- ACT-03・ACT-04 の権限判定（sprintExecution にチームメンバーの射影がない。#1067 と同じ状況）
- テストのプロファイルは `ddl-auto: create-drop` のため、マイグレーション SQL はテストで適用されない。SQL とエンティティの対応は目視で照合した
