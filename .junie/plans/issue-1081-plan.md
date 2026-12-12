# Issue #1081 UC-SP-024 Sprint Scope Changeを記録する 実装計画

## 対象

- UC-SP-024「Sprint Scope Changeを記録する」（Urgentタスクの追加・削除による Sprint 範囲の変更を記録する。RDRA: AG-04 スプリント実行、BUC-SP-06、ACT-03（SM）、画面 SCR-015）
- 前提：#1077〜#1078 で `Task` と Urgent タスクの登録・更新・参照が実装済み。#1080 の User Story 関連付けはこのブランチに含まれていない（`Task.java` は変更しない）

## 計画の置き場

spec は「docs 配下（既存の計画置き場）」としているが、`docs/` 配下に計画の置き場はなく、既存の計画は `.junie/plans/issue-<番号>-plan.md`（#1077・#1078 など）にある。既存の置き場に合わせてここに置く。

## 前提

- 個別の UC 定義ファイルはない。Issue 本文「Urgentタスクの追加・削除によるSprint範囲の変更を記録する」を要件の正本とし、`ユースケース一覧.md`（UC-SP-024）、`BUC-SP-06 Urgentタスクの管理.md`（アクティビティ6・制約3「Urgentタスクの追加・削除はSprint範囲の変更として記録する」）、`INF-SP-13_SprintScopeChange_情報属性一覧.md`、`Sprint_Scope_Change属性一覧.md`（INF-IDB-02）を確認した
- `2_RDRASpec/項目辞書.md`・`2_RDRASpec/物理データモデル.md` には Scope Change の定義がない（優先順位1・2の資料に該当記述なし）。共通項目 `version`・`created_at`・`updated_at` は項目辞書に従う

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → UC 本文 → EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 資料ごとの記述 | 採用 | 根拠 |
|---|------|----------------|------|------|
| R1 | 変更種別 | INF-SP-13：追加・削除・更新。INF-IDB-02：ADD/REMOVE/UPDATE | `ADD`・`REMOVE` の2値（`ScopeChangeType`） | UC 本文（Issue 本文・BUC 制約3）と spec は「追加・削除」だけを挙げている |
| R2 | 理由の必須性 | INF-SP-13：必須 | 任意（null 可、最大 `SprintScopeChange.REASON_MAX_LENGTH` = 1000 文字） | spec が「理由（任意）」と明記している |
| R3 | ID の型 | INF-SP-13：UUID | Snowflake ID | AGENTS.md の ID 規約 |
| R4 | 変更の単位 | INF-SP-13：Task 単位。INF-IDB-02：Story 単位 | Task 単位 | UC 本文の対象は Urgent タスク。INF-IDB-02 はダッシュボード用の別モデル |
| R5 | before_state / after_state | INF-SP-13：任意 | 持たない | UC 本文と spec に記述がない |
| R6 | changed_by | INF-SP-13：必須。spec の列挙にはない | 記録者（`actorEmployeeId`）を `changed_by` に保持する | 既存の Urgent タスク API と同じく操作者を必須で受け取る。INF-SP-13 とも一致 |
| R7 | 日時の型 | 項目辞書：TIMESTAMPTZ。モジュール内の既存テーブル：TIMESTAMP | TIMESTAMP | モジュール内の既存テーブル（tasks・task_assignments）と揃える |

## 記録の契機

明示的な記録 API（`POST /api/v1/sprints/{sprintId}/scope-changes`）とする。`UrgentTaskRegistered` を受けた自動記録は採らない。タスクの削除・Sprint からの除外の操作が存在せず REMOVE を自動化できないこと、理由を入力できないこと、UC のアクターが ACT-03（人の操作）であることが理由。記録はタスク自体の状態を変えない（論理削除もしない）。

## Tidy First（振る舞いを変えない整理。テストより先に行う）

1. **T1 Urgent タスクの取得を `Tasks` に集約**：command パッケージにパッケージプライベートの `Tasks.requireActiveUrgent(TaskRepository, sprintId, taskId)` を作り、`UpdateUrgentTaskCommandService` の取得・404 処理を置き換える。例外型 `EntityNotFoundException` とメッセージ `Task not found: <id>` は一字一句同じ。新しい記録サービスも同じ処理を使う。query 側の `TaskQueryService` はパッケージが別でパッケージプライベートのクラスを共有できないため変更しない。整理の後、既存の small テストを変更せずに実行して全件成功を確認する。

## 設計判断

- **D1 エンドポイント**：`POST /api/v1/sprints/{sprintId}/scope-changes`。本文 `{"taskId","changeType":"ADD|REMOVE","reason"(任意),"actorEmployeeId"}`。成功時 200 で `id`・`sprintId`・`taskId`・`changeType`・`reason`・`changedBy`・`changedAt` を返す（ID は文字列）
- **D2 テーブル** `undecided_ag.sprint_scope_changes`：`id`（PK）、`sprint_id`（FK なし。sprints はスキーマ未指定で作成されており tasks と同じ扱い）、`task_id`（同じスキーマの `tasks(id)` への FK）、`change_type VARCHAR(20)`（CHECK `IN ('ADD','REMOVE')`）、`reason VARCHAR(1000)`（NULL 可）、`changed_by`（従業員は他モジュールのため FK なし）、`changed_at`、`version`、`created_at`、`updated_at`。記録は作成後に変更しない
- **D3 状態不整合（409）**：対象タスクの最新の記録（changed_at 降順、id 降順）を見て、最新が ADD のときの ADD、記録がないか最新が REMOVE のときの REMOVE を `IllegalStateException` とする。判定は保存より前に行う。同時に届いたリクエストの直列化は要求ソースにないため行わない（残課題）
- **D4 対象の存在確認**：Sprint は `Sprints.requireNotDeleted`、タスクは `Tasks.requireActiveUrgent`（未削除・同じ Sprint・URGENT）。満たさなければ 404
- **D5 権限判定**：行わない。sprintExecution にチームメンバーの射影がない（#1077・#1078 と同じ）
- **D6 イベント**：保存後に `SprintScopeChangeRecorded` を発行し、イベント発行ログで履歴を担保する
- **D7 例外ハンドラ**：新設せず、`SprintBoardExceptionHandler` の `assignableTypes` にコントローラを1行追加する（#1080 との衝突を最小にする）
- **D8 マイグレーションの版**：`V20261212140000`（他ブランチの V20261212100000・110000・120000 と重複しない）
- Sprint の状態（完了・キャンセル）による記録可否は判定しない（RDRA に規定がなく、既存の Urgent タスク登録・更新も判定していない）

## 実装内容

- spi：`ScopeChangeType`、`SprintScopeChange`、`SprintScopeChangeRecorded`
- internal：`SprintScopeChangeRepository`、`command/Tasks`（Tidy）・`RecordSprintScopeChangeCommand`・`RecordSprintScopeChangeCommandService`・`SprintScopeChangeInputs`、`query/SprintScopeChangeQueryService`、`presentation/RecordSprintScopeChangeRequest`・`SprintScopeChangeResponse`・`SprintScopeChangeCommandController`、`SprintBoardExceptionHandler`（対象追加）
- マイグレーション：`db/migration/ag/V20261212140000__add_sprint_scope_changes_table.sql`

## テスト（TDD、アサーションは AssertJ のみ）

- small：`spi/ScopeChangeTypeTest`、`spi/SprintScopeChangeTest`、`internal/command/RecordSprintScopeChangeCommandServiceTest`、`internal/presentation/SprintScopeChangeCommandControllerTest`、`internal/SprintScopeChangeMigrationTest`
- medium（`@Tag("medium")`、`TestcontainersConfiguration` を Import）：`internal/RecordSprintScopeChangeMediumTest`
- 実装前にテストを書き、未実装の型によるコンパイルエラー（Red）を確認してから実装する

## スコープ外

- Scope Change の一覧・参照 API（参照する UC は別）、変更種別 UPDATE と before/after、Story 単位の Scope Change（INF-IDB-02）、フロントエンド（SCR-015）、項目辞書・物理データモデルへの追記

## 検証

- `./gradlew :backend:mediumTest --tests 'undecided.agiloom.sprintExecution.*'`
- `./gradlew :backend:test`（small 全件）
