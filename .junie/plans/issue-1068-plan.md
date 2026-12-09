# Issue #1068 UC-SP-010 障害を更新する 実装計画

## 対象

- UC-SP-010「障害を更新する」（RDRA: AG-04 スプリント実行、BUC-SP-03、ACT-03／ACT-04、SCR-015）
- 障害（INF-SP-04）の解消状況・担当を修正する
- 後置条件で EVT-SP-009「障害が更新された」を発行する。EVT-SP-009 の処理フロー 2 に従いアクティビティ（INF-SP-07）も記録し、
  EVT-SP-016（ActivityRecorded）を発行する

## 前提

- 障害の登録（#1067、PR #1214）が develop 未マージのため、origin/develop から作成したブランチに
  origin/modulith-learning-1067 をマージして基点とする（#1214 マージ後は差分が #1068 分のみになる）
- 更新系 API・例外処理・テスト構成は #1065（Sprint Goal 更新）・#1066（ボード更新）・#1067（障害登録）に倣う
  （スプリント配下のリソース、PUT、成功時 200、Problem Details、操作者は `actorEmployeeId` で受け取る）

## 調査結果（2026-12-09）

- `spi/Impediment` に `startWorkingOn`（NEW → IN_PROGRESS）、`resolve`（IN_PROGRESS → RESOLVED、resolved_at 設定）、
  `update`（title 等）があるが呼び出し元は無い。ドキュメントの状態遷移は NEW → IN_PROGRESS → RESOLVED
- `ImpedimentStatus` は NEW／IN_PROGRESS／RESOLVED。`ActivityType` に IMPEDIMENT_RESOLVED はあるが「更新」に当たる値は無い
- 項目辞書・物理データモデル（2_RDRASpec）は AG-01 のみで、障害の定義は無い。属性は「障害属性一覧」（INF-SP-04）、
  イベントは「EVT-SP-009 障害が更新された」「同_イベント属性一覧」による

### RDRA 資料間の食い違い

| 論点 | 資料ごとの記述 | 採用 |
|------|----------------|------|
| 「解消状況」の対応項目 | UC: 解消状況。EVT 概要: 解消状況（テキスト）。EVT 属性一覧: status（Enum）・resolved_at | 解消状況＝status（NEW／IN_PROGRESS／RESOLVED）。resolved_at は RESOLVED への遷移時にシステムが設定 |
| 必須性 | UC 制約1: 解消状況は必須。EVT: status は任意 | 必須性は UC が正。status 必須、担当は任意 |
| updated_by（更新者） | EVT-SP-009: 必須。属性一覧に列は無い | テーブルには持たない。リクエストの `actorEmployeeId`（必須）で受け取り、イベントの updatedBy とアクティビティの actor_id に入れる（#1067 と同じ） |
| 状態遷移 | RDRA に規定無し。既存エンティティ: NEW → IN_PROGRESS → RESOLVED | 既存エンティティに従う（下記） |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | API は `PUT /api/v1/sprints/{sprintId}/impediments/{impedimentId}`。本文 `{"status","assigneeId","actorEmployeeId"}`（ID は文字列）。応答は 200 で再読込した `ImpedimentResponse` | 既存の更新系パターン、指示 |
| 2 | 全項目更新とし、assigneeId を省略すると担当を外す（未割り当て） | #1065 の PUT（全項目更新）に倣う |
| 3 | スプリント不在・論理削除済み、障害不在・論理削除済み・別スプリントの障害は EntityNotFoundException → 404 | EVT-SP-009 制約2、指示 |
| 4 | status 未指定・不正な値、actorEmployeeId 未指定、ID が数値でないときは 400 | UC 代替フロー 4a、EVT バリデーションルール1 |
| 5 | 状態遷移: 同じ状態のまま（担当のみ変更）、NEW → IN_PROGRESS、IN_PROGRESS → RESOLVED を許可。NEW → RESOLVED、後戻り（IN_PROGRESS → NEW）、解消済み（RESOLVED）の障害の更新は IllegalStateException → 409 | 既存エンティティの遷移（`startWorkingOn`／`resolve`）、指示 |
| 6 | 遷移はエンティティ `Impediment#changeResolution(status, assigneeId, now)` に集約し、既存の `startWorkingOn`／`resolve` を使う | ドメインロジックをエンティティに置く |
| 7 | 楽観ロックの失敗（OptimisticLockingFailureException）も 409 | #1065 に倣う |
| 8 | アクティビティは RESOLVED への遷移時に IMPEDIMENT_RESOLVED（説明「障害を解消: <title>」）、それ以外は新設の IMPEDIMENT_UPDATED（説明「障害を更新: <title>」） | EVT-SP-009 処理フロー 2。区分値は英語コードの enum（ADR-003） |
| 9 | イベント `ImpedimentUpdated`（EVT-SP-009: impedimentId, sprintId, status, assigneeId, resolvedAt, updatedBy, occurredAt）を spi に置き、保存後に発行。続けて `ActivityRecorded` を発行 | UC 後置条件、EVT 属性一覧 |
| 10 | 日時は `LocalDateTime.now(clock)`、アクティビティ ID は `SnowflakeIdGenerator#nextIdValue()` | AGENTS.md、指示 |

## Tidy First

- 不要。既存の登録用コード（`ImpedimentCommandController`／`ImpedimentExceptionHandler`）に更新を追加する

## 実装内容

- spi: `Impediment#changeResolution`、`ImpedimentUpdated`、`ActivityType.IMPEDIMENT_UPDATED`
- internal/command: `UpdateImpedimentCommand`、`UpdateImpedimentCommandService`
- internal/presentation: `UpdateImpedimentRequest`、`ImpedimentCommandController`（PUT 追加）、
  `ImpedimentExceptionHandler`（409 の追加）
- DB 変更なし（activity_type は VARCHAR(30) で新しいコード値を格納できる）

## テスト（TDD、アサーションは AssertJ のみ）

- small: `UpdateImpedimentCommandServiceTest`（状態遷移の可否、resolved_at、担当変更・解除、Clock 由来の日時、
  アクティビティ種類、2 イベント発行、必須未入力、スプリント／障害の不在・削除済み・別スプリント）
- small: `ImpedimentCommandControllerTest` に PUT の 200・400・404・409 を追加
- medium: `UpdateImpedimentMediumTest`（Testcontainers で更新・version 加算・アクティビティの永続化、イベント発行、不在）

## 検証

- small ＋ medium（対象クラス）、backend small 全体（`./gradlew :backend:test`）

## 残課題

- 更新権限（開発者・SM のみ、EVT-SP-009 制約1）の判定（sprintExecution にチームメンバーの射影が無い）
- 担当者の存在確認（従業員の射影が無い）
- クライアントからの version 受け渡しによる楽観ロック（既存の更新 API も未対応）
- EVT-SP-009 後続の通知（UC-SP-013）
- 項目辞書・物理データモデルへの AG-04（障害）の追記
