# Issue #1066 UC-SP-008 ボードを更新する 実装計画

## 対象

- UC-SP-008「ボードを更新する」（RDRA: AG-04 スプリント実行、BUC-SP-02、ACT-04、SCR-015）
- カンバンボード上で Sprint Backlog項目（INF-SP-03）の状態を移動し、アクティビティ（INF-SP-07）を記録する
- 後置条件で EVT-SP-007「ボードが更新された」と EVT-SP-016「アクティビティが記録された」を発行する

## 前提

- origin/develop を基点にする（#1064 UC-SP-004・#1065 UC-SP-005 はマージ済み）
- 状態変更 API・権限外の扱いは requirementBacklog の `ChangeBacklogItemStatusCommandService`
  （`PATCH /api/v1/backlog-items/{id}/status`、操作者は `actorEmployeeId` で受け取る、不正遷移は IllegalStateException → 409）に倣う
- エンティティの整備（Snowflake 採番・version・undecided_ag スキーマ・Flyway 追加）は #1064（SprintGoal）に倣う

## 調査結果（2026-12-09）

- `spi/SprintBacklogItem`（status: `TaskStatus`、assigneeId 等）と `spi/Activity`（activityType: `ActivityType`）は既にあるが、
  呼び出し元が無く、`@GeneratedValue(IDENTITY)`・スキーマ未指定・version 無し。Flyway のテーブルも無い
  （テストは ddl-auto create-drop のため動くが、本番ではテーブルが無い）
- `TaskStatus` は TODO／IN_PROGRESS／IN_REVIEW／DONE。SCR-015 の状態「未着手／作業中／レビュー中／完了」と一致する
- `ActivityType.BOARD_UPDATED` が既にある
- ステートマシン図_タスク: 未着手→作業中（UC-SP-007）、作業中→完了（UC-SP-008）。レビュー中は図に無い
- 条件 COND-SP-02「作業中のタスクは担当者が設定されていること」、COND-SP-04「定義された状態遷移のみ許可」
- UC-SP-006（Sprint Backlog作成）は未実装のため、Sprint Backlog項目を作る API は無い（テストはリポジトリで直接作る）

### RDRA 資料間の食い違い

| 論点 | 資料ごとの記述 | 採用 |
|------|----------------|------|
| 状態の種類 | ステートマシン図: 未着手／作業中／完了。SCR-015: 未着手／作業中／レビュー中／完了。API 設計書: TODO／IN_PROGRESS／DONE／CANCELLED／BLOCKED | 既存 `TaskStatus`（SCR-015 と一致）の 4 状態。CANCELLED／BLOCKED は追加しない |
| 許可する遷移 | ステートマシン図はレビュー中を含まない | TODO→IN_PROGRESS、IN_PROGRESS→IN_REVIEW／DONE、IN_REVIEW→DONE／IN_PROGRESS（レビュー差し戻し）。DONE は終端。同じ状態への移動・後戻り（→TODO）は不可 |
| 更新対象 | API 設計書は `tasks` テーブル（`PATCH /api/v1/tasks/{id}/status`）。UC・EVT-SP-007 は Sprint Backlog項目（INF-SP-03） | UC が正。Sprint Backlog項目（`SprintBacklogItem`）を更新する |
| テーブル構造 | 物理データモデル（2_RDRASpec）は AG-01 のみ。詳細設計の `sprint_backlogs` はキャパシティを持つ別物（Sprint Backlog 見出し） | 既存エンティティの属性で `undecided_ag.sprint_backlog_items` を新設（`sprint_backlogs` は詳細設計の見出し用に空けておく）。アクティビティは `undecided_ag.activities` |
| アクティビティの対象項目 | EVT-SP-016 は target_item_id（任意）を持つ。アクティビティ属性一覧には無い | 持つ（`target_item_id`、任意）。ボード更新では Sprint Backlog項目 ID を入れる |
| アクティビティ説明の最大長 | EVT-SP-016: 1000 文字。既存エンティティ: 2000 | 項目辞書に定義が無いため既存エンティティの 2000 を定数化して維持（説明はシステムが生成する短い文） |
| actor_id の型 | 属性一覧: UUID | 主キー規約に合わせ Snowflake ID |
| updated_by（更新者） | EVT-SP-007 は必須 | 持つ。#1065 では持たなかったが、Activity の actor_id が必須のため、requirementBacklog の先例に倣いリクエストの `actorEmployeeId`（必須）で受け取る |
| 完成の定義（DoD）チェック | EVT-SP-007 バリデーション 2、SCR-015 | 対象外（DoD 情報が未実装）。残課題 |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | API は `PATCH /api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/status`。本文 `{"status":"IN_PROGRESS","actorEmployeeId":"..."}`。応答は 200 で再読込した `SprintBacklogItemResponse`（ID は文字列） | 既存の状態変更 API（PATCH …/status）に倣う。スプリント配下のリソースとして表す |
| 2 | スプリント不在・論理削除済み、Sprint Backlog項目不在・論理削除済み・別スプリント所属は EntityNotFoundException → 404 | UC 前置条件、指示 |
| 3 | 入力不足（status・actorEmployeeId 未指定、ID が数値でない）は 400 | 既存の Bean Validation／IllegalArgumentException の扱い |
| 4 | 不正な状態遷移・担当者未設定での作業中への移動（COND-SP-02）は IllegalStateException → 409 | 代替フロー 3a、COND-SP-02／04。既存の更新系（BacklogItem、SprintGoal）で IllegalStateException は 409 |
| 5 | 遷移ルールは `TaskStatus#canTransitionTo` に置き、`SprintBacklogItem#moveTo` が検証する | 区分値の分岐は enum 定数で判定する（ADR-003） |
| 6 | 同じトランザクションで `Activity`（BOARD_UPDATED、説明「TODO → IN_PROGRESS」、対象項目 ID）を記録する | UC 基本フロー 5 |
| 7 | イベント `BoardUpdated`（EVT-SP-007）と `ActivityRecorded`（EVT-SP-016）を spi に置き、保存後に発行する | UC 後置条件 |
| 8 | 楽観ロックの version はクライアントから受け取らない。OptimisticLockingFailureException は 409 | 既存の更新 API と同じ（#1065 判断 6） |
| 9 | 日時は `Clock` 由来の `LocalDateTime.now(clock)` | 指示 |
| 10 | ID は `SnowflakeIdGenerator#nextIdValue()` で採番（Activity） | AGENTS.md の ID 規約 |

## Tidy First

- 振る舞いを変える整備（エンティティの Snowflake 採番化・version・スキーマ・テーブル追加）は feat コミットに含める（#1064 と同じ）

## 実装内容

- spi: `TaskStatus#canTransitionTo`、`SprintBacklogItem#moveTo`・version・スキーマ／テーブル名変更・IDENTITY 削除、
  `Activity` の target_item_id・スキーマ・IDENTITY 削除・`DESCRIPTION_MAX_LENGTH`、`BoardUpdated`、`ActivityRecorded`
- internal/command: `MoveSprintBacklogItemCommand`、`MoveSprintBacklogItemCommandService`
- internal/query: `SprintBacklogItemQueryService`
- internal/presentation: `MoveSprintBacklogItemRequest`、`SprintBacklogItemResponse`、`SprintBoardCommandController`、
  `SprintBoardExceptionHandler`
- Flyway: `V20261209170000__add_sprint_backlog_items_and_activities_tables.sql`（undecided_ag、FK はスキーマ内に閉じ、sprints へは張らない）

## テスト（TDD、アサーションは AssertJ のみ）

- small: `TaskStatusTest`（許可／不許可の全組合せ）、`SprintBacklogItemTest` に moveTo（遷移・担当者必須・更新日時）
- small: `MoveSprintBacklogItemCommandServiceTest`（状態更新・アクティビティ記録・2 イベント発行・不正遷移 409 相当・
  担当者未設定・スプリント／項目の不在・削除済み・別スプリント・入力不足）
- small: `SprintBoardCommandControllerTest`（200・400・404・409 の Problem Details）
- medium: `MoveSprintBacklogItemMediumTest`（Testcontainers で状態・version の永続化、アクティビティの永続化、イベント発行、不正遷移）

## 検証

- small ＋ medium（対象クラス）、backend small 全体（`./gradlew :backend:test`）

## 残課題

- 更新権限（開発者・SM のみ、EVT-SP-007 制約 1）の判定（sprintExecution にチームメンバーの射影が無い）
- 完成の定義（DoD）を満たさない完了への移動の拒否（DoD 情報が未実装）
- スプリントの状態（完了・キャンセル済みスプリントのボード更新可否）の規定が RDRA に無い
- EVT-SP-007 後続の通知（UC-SP-013）
- 項目辞書・物理データモデルへの AG-04（Sprint Backlog項目・アクティビティ）の追記
