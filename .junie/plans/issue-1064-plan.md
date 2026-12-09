# Issue #1064 UC-SP-004 Sprint Goalを設定する 実装計画

## 対象

- UC-SP-004「Sprint Goalを設定する」（RDRA: AG-04 スプリント実行、BUC-SP-01、ACT-02／03／04、SCR-014）
- 作成対象は INF-SP-02 Sprint Goal（INF-SP-01 スプリントと 1 対 1）。設定後に EVT-SP-003「Sprint Goalが設定された」を発行する
- 入力はスプリントの目的（必須、500 文字以内）と関連項目（任意）

## 調査結果（2026-12-09）

- sprintExecution には `spi/SprintGoal` エンティティと `internal/SprintGoalRepository`（findBySprintId）が既にあるが、
  これを使うユースケース（コマンドサービス・API）は無い。Flyway マイグレーション（sprint_goals テーブル）も無い
- 既存 `SprintGoal` は `@GeneratedValue(IDENTITY)` を付けている（Snowflake ID 規約に反する）。
  一意制約の columnNames もプロパティ名（sprintId）で書かれている。スキーマ指定も無い
- sprintExecution のコマンド系は `internal/command`（〜CommandService）、`internal/presentation`（〜Controller）、
  `internal/query` のサブパッケージ構成。エラーを Problem Details に変換する ExceptionHandler はまだ無い
  （先例: productDiscovery の ProductGoalExceptionHandler は対象コントローラに限定した @RestControllerAdvice）
- 先例: #839 Product Goal 作成（CreateProductGoalCommandService、ProductGoalCreated、ProductGoalMediumTest）

### RDRA 資料間の食い違い

| 論点 | 資料ごとの記述 | 採用 |
|------|----------------|------|
| 目的の最大長 | UC 制約 2: 500 文字／EVT-SP-003 属性一覧: 2000 文字／既存エンティティ: 1000 | 500（下記 判断 2） |
| 項目辞書・物理データモデル | `2_RDRASpec/項目辞書.md`・`物理データモデル.md` は AG-01 のみで、Sprint Goal の定義が無い | UC と既存エンティティから導く |
| 目的の必須性 | UC 制約 1: 必須／EVT-SP-003: 必須 | 必須（UC が正） |
| 関連項目 | EVT-SP-003: 任意の文字列（バックログ項目のリスト）。上限の記載なし | 任意・既存エンティティの 2000 文字 |
| created_by（設定者） | EVT-SP-003 属性一覧は必須 | 今回は持たない（判断 6） |
| スプリントの goal 列 | sprints.goal（INF-SP-01 側）にも目標の列がある | 同期しない（判断 7） |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | 既存の `SprintGoal` 集約を使い、設定用のコマンドサービス・API・イベントを追加する | 指示「既存パターンに倣う」。INF-SP-02 は INF-SP-01 と別の情報（1 対 1） |
| 2 | 目的（goal_description）は必須・最大 500 文字。定数 `SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH` を単一の情報源とする | 項目辞書に定義が無いため、正本の UC 制約 2 を採る（ADR-002 の定数化） |
| 3 | 関連項目（related_items）は任意・最大 2000 文字（定数 `RELATED_ITEMS_MAX_LENGTH`）。指定する場合は空白のみ不可 | 既存エンティティの定義。項目辞書 1.3「任意項目は入力するなら最小長 1」 |
| 4 | スプリントが存在しない（または論理削除済み）場合は EntityNotFoundException → 404 | UC 前置条件・EVT-SP-003 制約 2。指示「存在しない対象は 404」 |
| 5 | 既に Sprint Goal が設定済みのスプリントへの設定は IllegalStateException → 409。変更は UC-SP-005（更新）で行う | 情報ER図 REL-01（1 対 1）・一意制約 uk_sprint_goals_sprint |
| 6 | イベント `SprintGoalSet`（sprintGoalId, sprintId, goalDescription, relatedItems, occurredAt）を spi に置き、保存後に発行する。created_by は持たない | sprintExecution・productDiscovery の既存イベントは操作者を持たず、認証ユーザーをサービスへ渡す仕組みも未整備。必要になったら別 Issue で追加 |
| 7 | sprints.goal 列とは同期しない | 情報モデルは Sprint Goal を別情報としている。sprints.goal の扱い（廃止・射影）は別途判断 |
| 8 | ID は Snowflake（SnowflakeIdGenerator）で採番し、`@GeneratedValue(IDENTITY)` を外す。楽観ロック用の version 列を追加する | AGENTS.md の ID・排他制御の規約。UC-SP-005（更新）で使う |
| 9 | テーブルは `undecided_ag.sprint_goals`（Flyway: db/migration/ag）。sprints への FK は張らない | sprints テーブルはスキーマ未指定で作成されており（マイグレーション上は既定スキーマ）、スキーマ跨ぎの FK を避けるため。sprint_id の一意制約は張る |
| 10 | API は `POST /api/v1/sprints/{sprintId}/goal`。ボディは goalDescription・relatedItems、応答は 200 で Sprint Goal（ID は string） | 既存 SprintCommandController・ProductGoalCommandController の流儀（200 応答、ID は文字列） |
| 11 | エラーは RFC 9457 Problem Details。`SprintGoalExceptionHandler` を SprintGoalCommandController 限定で追加（Bean Validation 違反・IllegalArgumentException → 400、EntityNotFoundException → 404、IllegalStateException → 409） | 指示・ProductGoalExceptionHandler。既存のスプリント API の挙動は変えない |
| 12 | 日時は Clock 経由（LocalDateTime.now(clock)） | 指示・既存サービス |

## 作業手順

1. docs: 本計画を記録する
2. test（TDD）:
   - small: `SetSprintGoalCommandServiceTest`（正常・イベント発行・必須/最大長・スプリント不在/削除済み・設定済み）
   - small: `SprintGoalCommandControllerTest`（200・400・404・409 の Problem Details）
   - medium: `SetSprintGoalMediumTest`（Testcontainers で保存・参照・イベント発行・一意性）
3. feat: エンティティ修正（定数・version・ID 採番方式・スキーマ）、Flyway マイグレーション、
   コマンド・サービス・イベント・クエリ・リクエスト/レスポンス・コントローラ・例外ハンドラ
4. 検証: small ＋ medium（対象クラス）＋ `./gradlew :backend:test`

## 残課題

- EVT-SP-003 の created_by（設定者）の付与（認証ユーザーの受け渡し方の決定が必要）
- sprints.goal 列と Sprint Goal の関係整理
- EVT-SP-003 の後続処理（アクティビティ記録・通知）は UC-SP-013 等で扱う
- 項目辞書への AG-04（Sprint Goal）の追記
