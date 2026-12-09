# Issue #1069 UC-SP-011 障害を参照する 実装計画

## 対象

- UC-SP-011「障害を参照する」（RDRA: AG-04 スプリント実行、BUC-SP-03、ACT-02〜05、SCR-015）
- 登録された障害（INF-SP-04）の一覧・詳細を確認する。代替フロー・関連イベントは無い（参照のみ）

## 前提

- ブランチ `modulith-learning-1069` を origin/develop（#1067・#1068 マージ済み）から作成
- 参照系 API・例外処理・テスト構成は #1067（障害登録）・#1068（障害更新）と既存の参照系
  （`SprintQueryController` 等）に倣う

## 調査結果（2026-12-09）

- `internal/query/ImpedimentQueryService` は `findById` のみ（登録・更新の応答の再読込用）
- `ImpedimentRepository` に `findBySprintId`／`findBySprintIdAndStatus` があるが、論理削除の除外と並び順の指定が無い
- `ImpedimentCommandController#toResponse` がエンティティ → `ImpedimentResponse` の変換を持つ（参照側でも使う）
- `ImpedimentExceptionHandler` は `ImpedimentCommandController` のみを対象にしている
- 項目辞書・物理データモデル（2_RDRASpec）は AG-01 のみで、障害の定義は無い。テーブル構造は
  `V20261209190000__add_impediments_table.sql`（#1067）による。SCR-015 はサイドバーに「障害一覧」を表示し、
  「障害を参照」はリンククリックで詳細を表示する

### RDRA 資料間の食い違い

| 論点 | 資料ごとの記述 | 採用 |
|------|----------------|------|
| 一覧の範囲 | UC: 「障害の一覧」（範囲の規定なし）。SCR-015: スプリントの Sprint Board のサイドバー | スプリント単位の一覧とする |
| 一覧の並び順 | 規定なし | 登録日時の昇順、同時刻は ID の昇順（登録順で安定させる） |
| 表示権限（制約1） | UC: ログインユーザーは参照権限を持つこと | 認証・認可は API Gateway／authorization に寄せる方針のため、本 Issue では判定しない（残課題） |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | 一覧 `GET /api/v1/sprints/{sprintId}/impediments`、詳細 `GET /api/v1/sprints/{sprintId}/impediments/{impedimentId}`。応答は 200 で `ImpedimentResponse`（一覧はその配列、ID は文字列） | 既存の登録・更新 API と同じリソースパス、参照系パターン |
| 2 | 一覧はスプリント不在・論理削除済みなら 404。該当障害が無ければ空配列 | 更新（#1068）のスプリント存在確認に倣う |
| 3 | 詳細は障害不在・論理削除済み・別スプリントの障害なら 404 | 更新（#1068）と同じ判定 |
| 4 | ID が数値でないときは 400（NumberFormatException → IllegalArgumentException のハンドラ） | 既存ハンドラ、指示 |
| 5 | 論理削除済みの障害は一覧から除外する | `deleted_at` の意味 |
| 6 | 参照用コントローラ `ImpedimentQueryController` を新設し、`ImpedimentExceptionHandler` の対象に加える（エラーは RFC 9457） | コマンド／クエリのコントローラ分離（Sprint 等の既存構成） |
| 7 | 不在判定は `ImpedimentQueryService` に置き、EntityNotFoundException を投げる | 更新サービスと同じ例外で 404 に統一 |
| 8 | 並び順はリポジトリの派生クエリ `findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc` で DB 側に任せる | 参照処理を単純に保つ |
| 9 | 日時を生成しない（参照のみ）ため Clock は不要 | — |

## Tidy First

- エンティティ → 応答の変換を `ImpedimentCommandController#toResponse` から `ImpedimentResponse.from(Impediment)` に移す
  （振る舞いは変えない。参照コントローラと共用するため）

## 実装内容

- internal: `ImpedimentRepository#findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc`
- internal/query: `ImpedimentQueryService#findAllBySprintId`、`#getBySprintIdAndId`
- internal/presentation: `ImpedimentQueryController`（GET 2 本）、`ImpedimentExceptionHandler`（対象追加）
- DB 変更なし

## テスト（TDD、アサーションは AssertJ のみ）

- small: `ImpedimentQueryServiceTest`（一覧の委譲・スプリント不在／削除済みで例外、詳細の取得・不在／削除済み／別スプリントで例外）
- small: `ImpedimentQueryControllerTest`（一覧・詳細の 200、空配列、404、数値でない ID の 400、Problem Details）
- medium: `ViewImpedimentMediumTest`（Testcontainers で並び順・論理削除の除外・別スプリントの除外・詳細取得・不在）

## 検証

- small ＋ medium（対象クラス）、backend small 全体（`./gradlew :backend:test`）

## コミット

- docs（本計画）→ refactor（Tidy First）→ test → feat

## 残課題

- 参照権限（UC 制約1）の判定
- 状態での絞り込み（既存の `findBySprintIdAndStatus`）は UC に要求が無いため API には出さない
- 項目辞書・物理データモデルへの AG-04（障害）の追記
