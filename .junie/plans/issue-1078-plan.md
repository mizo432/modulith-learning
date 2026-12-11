# Issue #1078 UC-SP-021 Urgentタスクを更新する 実装計画

## Tidy First（振る舞いを変えない整理、3回。テストより先に行う）

各整理の後に、既存の small テストを変更せずに実行して全件成功を確認する。例外の型・メッセージ・HTTP ステータスは変えない。

1. **T1 必須チェックを `TaskInputs` へ移す**：`internal/command/RegisterUrgentTaskCommandService` の `private static require` を削除し、パッケージプライベートの `TaskInputs.requireNonNull(value, name)` に移す。メッセージ `Task <name> must not be null` は一字一句同じ。更新サービス（UC-SP-021）も同じ検査を使う。
2. **T2 ID 変換を `Ids` に統一**：presentation の Sprint 系コントローラ（`SprintQueryController`・`SprintSettingsQueryController`・`SprintCommandController`・`SprintGoalCommandController`・`SprintSettingsCommandController`・`SprintGoalQueryController`）に残る `SnowflakeId.of(Long.parseLong(x))` を既存の `Ids.of(x)` に置き換える（spec「ID 変換は既存の `Ids` ヘルパーを使う」）。`Ids.of` は同じ式なので例外の型（`NumberFormatException`）は変わらない。
3. **T3 `TaskStatus` の Javadoc を実態に合わせる**：Sprint Backlog項目（INF-SP-03）とタスク（INF-SP-10、UC-SP-021）が同じ状態と遷移表を共用していることを記載する。コメントのみの変更。

## 対象

- UC-SP-021「Urgentタスクを更新する」（Urgentタスクの進捗・担当者・優先順位を更新する。RDRA: AG-04 スプリント実行、BUC-SP-06、ACT-03（SM）・ACT-04（開発者）、画面 SCR-015）
- 前提：#1077 で `Task` と Urgent タスク登録（UC-SP-020）が実装済み

## 前提

- 個別の UC 定義ファイルはない。`ユースケース一覧.md`（UC-SP-021）、`BUC-SP-06 Urgentタスクの管理.md`、`INF-SP-10_タスク_情報属性一覧.md`、`タスク割り当て属性一覧.md`（INF-SP-11）、`情報ER図.md`、`条件一覧.tsv` から仕様を確認した
- `2_RDRASpec/項目辞書.md`・`2_RDRASpec/物理データモデル.md` には AG-04 のタスクの定義がない（優先順位1・2の資料に該当記述なし）
- 同じモジュールの障害更新（UC-SP-010）を手本にする

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → UC・BUC 本文 → EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 資料ごとの記述 | 採用 | 根拠 |
|---|------|----------------|------|------|
| R1 | 担当者の持ち方 | 詳細設計 API は単一の `assigneeId`。BUC-SP-06・INF-SP-10/11・情報ER図は別の対応表（1対多） | 対応表 `task_assignments`（`TaskAssignment`）。1タスクに 0〜n 人 | BUC 本文（優先順位3）、情報モデル、ER図が一致。詳細設計は正本ではない |
| R2 | 担当者 ID の型 | INF-SP-11 は UUID | Snowflake ID | AGENTS.md の ID 規約（#1077 R5 と同じ） |
| R3 | 状態遷移 | INF-SP-10 は4状態。詳細設計は5状態 | 既存の `TaskStatus.canTransitionTo` を使う | `TaskStatus` の遷移は INF-SP-10 の状態遷移表と一致（COND-SP-04） |
| R4 | 優先順位の範囲 | INF-SP-10 は Integer・任意・「数値が小さいほど優先度高」。範囲の規定なし | 任意（null 可）、1以上（`Task.PRIORITY_MIN = 1`）、上限なし | 1 を最上位とする順位のため 0 以下は拒否。ADR-002 に従い定数化 |
| R5 | 担当者必須（COND-SP-02） | 対象は UC-SP-007・BUC-SP-02 | Urgentタスクには適用しない | 対象に UC-SP-021・BUC-SP-06 が含まれない。INF-SP-10 の遷移表にも条件がない |
| R6 | エンドポイント | 詳細設計は `PUT /api/v1/tasks/{id}` | `PUT /api/v1/sprints/{sprintId}/urgent-tasks/{taskId}`、成功時 200 で更新後のタスクを返す | 登録 API と障害更新 API の形に合わせる |

## 設計判断

- 全項目を置き換える PUT とする（状態は必須。担当者・優先順位を省略すると担当者なし・優先順位なしにする）。障害更新（UC-SP-010）と同じ形
- 現在と同じ状態の指定は遷移なしとして扱う（担当者・優先順位だけの更新を可能にするため）。それ以外は `TaskStatus.canTransitionTo` で検証し、違反は `IllegalStateException`（409）
- 完了日時（completed_at）は、完了以外の状態から完了へ遷移したときだけ現在時刻を記録する。完了済みのタスクを再度更新しても最初の完了日時を保つ
- 担当者は既存の割り当てとの差分で置き換える（なくなった担当者の行だけ削除、新しい担当者の行だけ追加。続けて担当する人の割り当て日時を保つ）。指定の重複は1件にまとめる
- 対象タスクは、論理削除されておらず、指定スプリントに所属し、種類が URGENT のものに限る。それ以外は 404
- 更新後に `UrgentTaskUpdated`（更新前後の状態・担当者・優先順位・完了日時）を発行し、状態遷移の履歴をイベント発行ログで担保する
- アクティビティ（INF-SP-07）は記録しない（要求ソースにない。#1077 と同じ）
- 例外ハンドラは新設しない（`UrgentTaskCommandController` は `SprintBoardExceptionHandler` の対象に登録済み）
- `task_assignments.task_id` は同じスキーマの `tasks` への FK を張る

## 実装内容

- spi：`Task`（`priority`・`completed_at`、`PRIORITY_MIN`、`update`、`isUrgent`）、`TaskAssignment`、`UrgentTaskUpdated`
- internal：`TaskAssignmentRepository`、`command/UpdateUrgentTaskCommand`・`UpdateUrgentTaskCommandService`・`TaskInputs.checkPriority`、`query/TaskQueryService.findAssignments`、`presentation/UpdateUrgentTaskRequest`・`UrgentTaskResponse`（担当者・優先順位・完了日時を追加）・`UrgentTaskCommandController`（PUT を追加）
- マイグレーション：`db/migration/ag/V20261211150000__add_task_priority_and_task_assignments.sql`

## テスト（TDD、アサーションは AssertJ のみ）

- small：`spi/TaskTest`、`internal/command/UpdateUrgentTaskCommandServiceTest`、`internal/presentation/UrgentTaskCommandControllerTest`
- medium（`@Tag("medium")`、`TestcontainersConfiguration` を Import）：`internal/UpdateUrgentTaskMediumTest`
- 実装前にテストを書き、未実装の型によるコンパイルエラー（Red）を確認してから実装する

## 検証

- `./gradlew :backend:mediumTest --tests 'undecided.agiloom.sprintExecution.*'`
- `./gradlew :backend:test`（small 全件）
