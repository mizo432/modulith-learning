# Issue #1067 UC-SP-009 障害を登録する 実装計画

## 対象

- UC-SP-009「障害を登録する」（RDRA: AG-04 スプリント実行、BUC-SP-03、ACT-03／ACT-04、SCR-015）
- 阻害要因、影響、担当を入力して障害（INF-SP-04）を登録する
- 後置条件で EVT-SP-008「障害が登録された」を発行する。EVT-SP-008 の処理フロー 2 に従いアクティビティ（INF-SP-07、
  IMPEDIMENT_ADDED）も記録し、EVT-SP-016（ActivityRecorded）を発行する

## 前提

- origin/develop を基点にする（#1064〜#1066 はマージ済み）
- 登録系 API・例外処理・テスト構成は #1064（Sprint Goal 設定）・#1066（ボード更新）に倣う
  （スプリント配下のリソース、成功時 200、Problem Details、操作者は `actorEmployeeId` で受け取る）

## 調査結果（2026-12-09）

- `spi/Impediment`（title／description／impact／assigneeId／status: `ImpedimentStatus` NEW／IN_PROGRESS／RESOLVED 等）と
  `internal/ImpedimentRepository` は既にあるが呼び出し元が無い。スキーマ未指定・version 無し・最大長が直書き。Flyway のテーブルも無い
- `ActivityType.IMPEDIMENT_ADDED` が既にある
- 項目辞書・物理データモデル（2_RDRASpec）は AG-01 のみで、障害の定義は無い。属性は「障害属性一覧」（INF-SP-04）、
  テーブル名は詳細設計の table一覧（`impediments`）による

### RDRA 資料間の食い違い

| 論点 | 資料ごとの記述 | 採用 |
|------|----------------|------|
| 入力項目と「阻害要因」の対応 | UC: 阻害要因・影響・担当。属性一覧／EVT-SP-008: title・description・impact・assignee_id | 阻害要因＝description（障害の詳細）。title は属性一覧・EVT で必須のため入力必須の見出しとして受け取る |
| 必須性 | UC 制約1: 阻害要因・影響は必須。属性一覧／EVT: impact は任意 | 必須性は UC が正。title・description・impact を必須、担当は任意 |
| description（阻害要因）の最大長 | UC 制約2: 1000 文字。EVT／API 設計書／既存エンティティ: 2000 | 項目辞書に定義が無いため正本の UC に従い 1000 |
| title の最大長 | EVT: 255。API 設計書・既存エンティティ: 200 | 既存エンティティ・API 設計書の 200 を定数化 |
| impact の最大長 | EVT・既存エンティティ: 1000 | 1000 |
| impact の DB 必須性 | 属性一覧: 任意 | 列は NULL 許容のまま（必須は登録時の入力検証で担保。UC-SP-010 更新時の扱いは別途） |
| assignee_id の型 | 属性一覧: UUID | 主キー規約に合わせ Snowflake ID |
| created_by（登録者） | EVT-SP-008: 必須。属性一覧に列は無い | テーブルには持たない。リクエストの `actorEmployeeId`（必須）で受け取り、イベントの createdBy とアクティビティの actor_id に入れる（#1066 と同じ） |
| エンドポイント | API 設計書: `POST /api/v1/impediments`（本文に sprintId）、201 | 既存の sprintExecution の API（goal・board）に倣い `POST /api/v1/sprints/{sprintId}/impediments`、成功時 200 |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | API は `POST /api/v1/sprints/{sprintId}/impediments`。本文 `{"title","description","impact","assigneeId","actorEmployeeId"}`（ID は文字列）。応答は 200 で再読込した `ImpedimentResponse`（ID は文字列） | 既存の登録系パターン、指示 |
| 2 | スプリント不在・論理削除済みは EntityNotFoundException → 404 | EVT-SP-008 制約2、指示 |
| 3 | 必須項目の未入力・空白、最大長超過、ID が数値でないときは 400（Bean Validation とサービスの IllegalArgumentException の両方で検証） | UC 代替フロー 3a、制約1・2 |
| 4 | 登録時の状態は NEW、resolved_at は null | 属性一覧・既存エンティティ |
| 5 | 最大長は `Impediment` の定数（TITLE_MAX_LENGTH=200、DESCRIPTION_MAX_LENGTH=1000、IMPACT_MAX_LENGTH=1000、STATUS_MAX_LENGTH=20）を単一の情報源にする | ADR-002 |
| 6 | 同じトランザクションでアクティビティ（IMPEDIMENT_ADDED、説明「障害を登録: <title>」、target_item_id は null）を記録する | EVT-SP-008 処理フロー 2。target_item_id は Sprint Backlog項目用のため入れない |
| 7 | イベント `ImpedimentRegistered`（EVT-SP-008）を spi に置き、保存後に発行。続けて `ActivityRecorded`（EVT-SP-016）を発行 | UC 後置条件 |
| 8 | ID は `SnowflakeIdGenerator#nextIdValue()` で採番、日時は `LocalDateTime.now(clock)` | AGENTS.md、指示 |
| 9 | `Impediment` を undecided_ag スキーマ・version 付き・IDENTITY 無しに整える | #1064／#1066 の整備に倣う |

## Tidy First

- 振る舞いを変える整備（エンティティのスキーマ・version・最大長定数・テーブル追加）は feat コミットに含める（#1064／#1066 と同じ）

## 実装内容

- spi: `Impediment`（スキーマ、version、最大長定数）、`ImpedimentRegistered`
- internal/command: `RegisterImpedimentCommand`、`RegisterImpedimentCommandService`、`ImpedimentInputs`
- internal/query: `ImpedimentQueryService`
- internal/presentation: `RegisterImpedimentRequest`、`ImpedimentResponse`、`ImpedimentCommandController`、`ImpedimentExceptionHandler`
- Flyway: `ag/V20261209190000__add_impediments_table.sql`（undecided_ag、sprints へ FK は張らない）

## テスト（TDD、アサーションは AssertJ のみ）

- small: `RegisterImpedimentCommandServiceTest`（登録内容・状態 NEW・日時・アクティビティ記録・2 イベント発行・担当任意・
  必須未入力／空白・最大長の境界値・スプリント不在／削除済み）
- small: `ImpedimentCommandControllerTest`（200・400・404 の Problem Details）
- medium: `RegisterImpedimentMediumTest`（Testcontainers で障害・version・アクティビティの永続化、イベント発行、スプリント不在）

## 検証

- small ＋ medium（対象クラス）、backend small 全体（`./gradlew :backend:test`）

## 残課題

- 登録権限（開発者・SM のみ、EVT-SP-008 制約1）の判定（sprintExecution にチームメンバーの射影が無い）
- 担当者の存在確認・氏名（assigneeName）の応答（従業員の射影が無い）
- スプリントの状態（完了・キャンセル済み）への登録可否の規定が RDRA に無い
- EVT-SP-008 後続の通知（UC-SP-013）
- 項目辞書・物理データモデルへの AG-04（障害）の追記
