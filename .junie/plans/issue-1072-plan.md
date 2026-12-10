# Issue #1072 UC-SP-014 スプリント進捗を確認する 実装計画

## 対象

- UC-SP-014「スプリント進捗を確認する」（RDRA: AG-04 スプリント実行、BUC-SP-04、ACT-02〜05、優先度 高、SCR-015）
- 作業状態・リスク・依存関係を共有する参照系ユースケース。代替フロー・関連イベントは無い

## 前提

- ブランチ `modulith-learning-1072` を origin/develop（#1066〜#1071 マージ済み）から作成
- 参照系 API・例外処理・テスト構成は #1069（障害を参照する）と既存の参照系
  （`ImpedimentQueryService`／`ImpedimentQueryController`、集約値の `SprintCapacity`）に倣う

## 調査結果（2026-12-10）

- `/api/v1/sprints` 配下に進捗を返す API は無い
- `SprintBacklogItemRepository` は `findBySprintId`／`findBySprintIdAndStatus` のみで、論理削除の除外と並び順の指定が無い
- `DependencyRepository#findBySourceItemIdInAndDeletedAtIsNull` は UC-SP-012 の循環判定用で並び順の指定が無い
- `ImpedimentRepository#findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc`（#1069）がそのまま使える
- `SprintBoardCommandController#toResponse` がエンティティ → `SprintBacklogItemResponse` の変換を持つ（参照側でも使う）
- `SprintQueryController` は存在しないスプリントで `IllegalArgumentException`（400）を投げ、RFC 9457 の例外ハンドラを持たない
- 項目辞書・物理データモデル（2_RDRASpec）に AG-04 の定義は無い。テーブル構造は
  `V20261209170000__add_sprint_backlog_items_and_activities_tables.sql`、`V20261209190000__add_impediments_table.sql`、
  `V20261210100000__add_sprint_dependencies_table.sql` による。DB 変更なし

### RDRA 資料間の食い違い（spec の優先順位で解決）

| 論点 | 資料ごとの記述 | 採用 | 根拠 |
|------|----------------|------|------|
| 参照する情報 | UC 本文: INF-SP-01・03 のみ。UC複合図 §7: INF-SP-01・03・04（障害）・05（依存関係） | 01・03・04・05 を参照する | UC の説明と基本フロー3が「リスク」「依存関係」の表示を明示しており、それを表す情報が INF-SP-04・05 である |
| リスクの中身 | UC に定義なし | スプリントの未解消の障害（状態が RESOLVED 以外、未削除） | 解消済みの障害は現時点のリスクではない。障害の全件は UC-SP-011 で参照できる |
| 状態の区分 | SCR-015: To Do / Doing / Done | `TaskStatus` の4値（TODO / IN_PROGRESS / IN_REVIEW / DONE） | 優先順位4（画面仕様は状態名の根拠にしない） |
| 進捗率 | SCR-015 ヘッダーに表示。計算式の定義なし（ビジネスルール.md にも無い） | DONE の件数 × 100 ÷ 総件数の小数切り捨て。項目0件なら 0 | 設計判断。100% は全件完了のときだけになるよう切り捨てる |
| API パス | 詳細設計（参考）: `GET /sprints/{id}/stats`（工数・velocity など現モデルに無い項目を含む） | `GET /api/v1/sprints/{sprintId}/progress` | 詳細設計は要求ソースではなく、応答の形も異なる。UC の英語名（Check Sprint Progress）に合わせた |
| 表示権限（制約1） | UC: 参照権限を持つこと | 本 Issue では判定しない（残課題） | 認証・認可は API Gateway／authorization に寄せる方針（#1069 と同じ） |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | 1本の集約 API `GET /api/v1/sprints/{sprintId}/progress` で、スプリントの基本情報（ID・タイトル・期間・状態）、状態ごとの件数、総件数、完了件数、進捗率、項目一覧、リスク一覧、依存関係一覧を返す。ID は文字列 | UC は1回の操作で3種類の情報を表示する |
| 2 | 状態ごとの件数は4状態すべてをキーに持ち、0件も含める | 表示側でキーの有無を判定させない |
| 3 | 項目・依存関係の並び順は登録日時の昇順、同時刻は ID の昇順。DB の派生クエリで決める | #1069 の設計判断8と同じ |
| 4 | 依存関係は依存元・依存先がともに対象スプリントの未削除項目で、依存関係自体も未削除のものに限る。項目0件なら検索しない（空の IN 句を避ける） | スプリントの進捗に関係する依存関係だけを表示する |
| 5 | スプリント不在・論理削除済みは 404、ID が数値でなければ 400（RFC 9457） | 共通規約。`SprintBoardExceptionHandler` の対象に新コントローラを加える |
| 6 | 区分値の判定は enum 定数（`TaskStatus.DONE`、`ImpedimentStatus.RESOLVED`）で行う | ADR-003 |
| 7 | 日時を生成しない（参照のみ）ため Clock は不要 | — |

## Tidy First

- エンティティ → 応答の変換を `SprintBoardCommandController#toResponse` から `SprintBacklogItemResponse.from(SprintBacklogItem)` に移す
  （振る舞いは変えない。進捗の応答と共用するため）

## 実装内容

- internal: `SprintBacklogItemRepository#findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc`、
  `DependencyRepository#findBySourceItemIdInAndDeletedAtIsNullOrderByCreatedAtAscIdAsc`（既存メソッドは残す）
- internal/query: `SprintProgress`（record）、`SprintProgressQueryService#getProgress`
- internal/presentation: `SprintProgressResponse`、`SprintProgressQueryController`、`SprintBoardExceptionHandler`（対象追加）
- DB 変更なし

## テスト（TDD、アサーションは AssertJ のみ）

- small: `SprintProgressQueryServiceTest`（件数・進捗率の切り捨て、IN_REVIEW を完了に数えない、0件、リスクの絞り込み、依存関係の絞り込み、スプリント不在／削除済み）
- small: `SprintProgressQueryControllerTest`（200 の応答形と文字列 ID、404、数値でない ID の 400、Problem Details）
- medium: `ViewSprintProgressMediumTest`（Testcontainers で並び順・論理削除と別スプリントの除外・空スプリント・不在）

## 検証

- small ＋ medium（対象クラス）、backend small 全体（`./gradlew :backend:test`）

## コミット

- docs（本計画）→ refactor（Tidy First）→ test → feat

## 残課題

- 参照権限（UC 制約1）の判定
- 項目辞書・物理データモデルへの AG-04 の追記
- フロントエンド（SCR-015）の実装
