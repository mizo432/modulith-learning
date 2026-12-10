# Issue #1070 UC-SP-012 依存関係を定義する 実装計画

## 対象

- UC-SP-012「依存関係を定義する」（RDRA: AG-04 スプリント実行、BUC-SP-02、ACT-04 開発チーム、優先度 高、SCR-015）
- Sprint Backlog項目（INF-SP-03）間の依存関係（INF-SP-05）を登録し、EVT-SP-010「依存関係が定義された」を発行する
- 代替フロー 4a／制約1／BR-SP-03: 循環参照を検出したらエラーにする

## 前提

- ブランチ `modulith-learning-1070` を origin/develop（#1066〜#1069 マージ済み）から作成
- コマンド／クエリ／プレゼンテーションの構成は #1066（MoveSprintBacklogItem）・#1067（RegisterImpediment）に倣う

## 調査結果（2026-12-10）

- `spi/Dependency`（`sprint_dependencies`）、`spi/DependencyType`（BLOCKS / REQUIRES / RELATES_TO）、
  `internal/DependencyRepository` は既にあるが未使用。
  - `@GeneratedValue(strategy = IDENTITY)` が付いており、Snowflake ID 規約（DB のシーケンス／IDENTITY を使わない）に反する
  - `@Table` にスキーマ指定が無く、Flyway のマイグレーションも存在しない（`backlog_item_dependencies` は requirementBacklog の別テーブル）
  - 楽観ロック用の version 列が無い。説明の最大長がリテラル `1000` 直書き（ADR-002 違反）
- `ActivityType.DEPENDENCY_ADDED` が既に定義されている
- 項目辞書・物理データモデル（2_RDRASpec）は AG-01 のみで、依存関係の定義は無い。
  詳細設計 `docs/23 詳細設計書/AG_アジルーム/01 データベース設計/02 テーブルカラム定義/index.md` の
  「33. sprint_dependencies」をテーブル構造の正とする
- 論理データモデル（AG-04）は Task に `dependency: String` を持つ（旧モデル）
- BR-SP-03「タスク間の依存関係に循環参照があってはならない」（ビジネスルール.md）

### RDRA 資料間の食い違いと解決

| 論点 | 資料ごとの記述 | 採用 | 根拠（優先順位） |
|------|----------------|------|------------------|
| テーブル構造 | 論理データモデル: Task.dependency（文字列）。DB 設計: `sprint_dependencies`（source_item_id, target_item_id, dependency_type, description, created/updated/deleted_at） | DB 設計の `sprint_dependencies` | 2. テーブル構造は物理データモデルが正 |
| FK の参照先 | DB 設計: `tasks.id`。実装: タスクは `sprint_backlog_items`（#1066） | `undecided_ag.sprint_backlog_items(id)` へ FK（同一モジュール・同一スキーマ内） | 2. 物理モデルの意図（依存元・依存先はタスク）を現行のテーブルに読み替え。モジュール内に閉じるので規約上 FK 可 |
| 依存の種類 | UC: 「依存の種類（先行/後続）」。DB 設計: CHECK `BLOCKS / REQUIRES / RELATES_TO` | 区分値は DB 設計の 3 値。先行/後続は依存の「向き」であり、BLOCKS（依存元が先行）/ REQUIRES（依存先が先行）で表現できる | 2. 物理データモデル（CHECK 制約）が正。4. 画面・UC 文言は区分値の根拠にしない |
| 説明の長さ | DB 設計: `TEXT`。既存エンティティ: `length = 1000` | 最大 1000 文字（定数 `Dependency.DESCRIPTION_MAX_LENGTH`）、列は `VARCHAR(1000)` | 1. 項目辞書に定義が無いため既存実装の値を維持し、障害（#1067）の説明列と揃える |
| 説明の必須 | UC: 記載なし。DB 設計: NULL 可 | 任意 | 3. UC に明示が無いので物理モデルに従う |
| EVT-SP-010 の属性 | ID・発生日時・依存元・依存先 | イベントには依存関係ID・スプリントID・依存元・依存先・種類・定義者・発生日時を載せる | 4. EVT 属性は項目の根拠にしないが、最低限の属性は含める |
| version 列 | DB 設計に無い | `version BIGINT NOT NULL DEFAULT 0` を追加 | AGENTS.md「排他制御は version 列による楽観ロックを前提」 |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | `POST /api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/dependencies`。body は `targetItemId`（必須）・`dependencyType`（必須）・`description`（任意）・`actorEmployeeId`（必須）。応答 200 で `DependencyResponse`（ID は文字列） | 「依存関係を定義する項目を選択」→ パスの項目が依存元。既存 API（#1066・#1067）の 200 応答に合わせる |
| 2 | 依存の向き: 辺「依存元 → 依存先」。BLOCKS は「依存元が依存先をブロックする（依存元が先行）」、REQUIRES は「依存元が依存先を必要とする（依存先が先行）」、RELATES_TO は順序を持たない関連 | DependencyType の名前の意味 |
| 3 | 循環チェック（BR-SP-03、UC 制約1）: 順序を持つ BLOCKS / REQUIRES を「先行 → 後続」の有向辺に正規化し、新しい辺を加えたグラフに閉路があれば拒否（409）。RELATES_TO は順序を持たないので循環判定の対象外 | UC・BR に明記されているため実装する |
| 4 | 循環判定は純粋なドメインロジック `internal/domain/DependencyCycleDetector` に置く（Spring 非依存、small テスト） | BusinessDayCounter 等と同じ domain パッケージ |
| 5 | 判定対象のグラフは、同一スプリントの Sprint Backlog項目を依存元とする未削除の依存関係 | 依存関係は同一スプリント内（設計 #6）なので十分 |
| 6 | 依存元・依存先とも同一スプリントの未削除の Sprint Backlog項目であること。スプリント不在・削除済み、項目不在・削除済み・別スプリント所属は 404 | 更新（#1066）の存在判定に倣う。DB 設計「スプリント内のバックログ項目間」 |
| 7 | 自分自身への依存は 400（入力不正） | 種類によらず無意味な入力 |
| 8 | 同じ依存元・依存先の組が未削除で既に存在する場合は 409 | UNIQUE(source_item_id, target_item_id) |
| 9 | 区分値が不正な文字列の場合は 400（HttpMessageNotReadableException） | 既存ハンドラ |
| 10 | 登録時にアクティビティ（DEPENDENCY_ADDED、target_item_id = 依存元）を記録し、EVT-SP-010（`DependencyDefined`）→ EVT-SP-016（`ActivityRecorded`）の順に発行する | 障害登録（#1067）と同じ流儀。ActivityType に既存 |
| 11 | 日時は `Clock` 経由の `LocalDateTime.now(clock)` | 共通規約 |
| 12 | 新規コントローラ `DependencyCommandController`、例外ハンドラ `DependencyExceptionHandler`（RFC 9457、400/404/409） | Impediment の構成に倣う |

## Tidy First（refactor:、振る舞いを変えない）

- `Dependency` から `@GeneratedValue(IDENTITY)` を外す（ID はアプリ側で Snowflake 採番。現状どこからも保存していない）
- `@Table(schema = "undecided_ag")` を付ける
- 説明・区分値の長さを定数 `DESCRIPTION_MAX_LENGTH` / `DEPENDENCY_TYPE_MAX_LENGTH` にする（ADR-002）

## 実装内容

- DB: `V20261210100000__add_sprint_dependencies_table.sql`（FK は同スキーマの sprint_backlog_items、UNIQUE、CHECK、インデックス）
- spi: `Dependency` に version、`DependencyDefined` イベント
- internal: `DependencyRepository#findBySourceItemIdInAndDeletedAtIsNull`、`#existsBySourceItemIdAndTargetItemIdAndDeletedAtIsNull`
- internal/domain: `DependencyCycleDetector`
- internal/command: `DefineDependencyCommand`、`DefineDependencyCommandService`
- internal/query: `DependencyQueryService#findById`
- internal/presentation: `DefineDependencyRequest`、`DependencyResponse`、`DependencyCommandController`、`DependencyExceptionHandler`

## テスト（TDD、アサーションは AssertJ のみ）

- small: `DependencyCycleDetectorTest`（直接循環・間接循環・BLOCKS/REQUIRES の向きの正規化・RELATES_TO 対象外・非循環）
- small: `DefineDependencyCommandServiceTest`（登録内容・アクティビティ・イベント順、入力不足・自己参照で 400 相当、
  スプリント／項目の不在・削除済み・別スプリントで EntityNotFoundException、重複・循環で IllegalStateException、説明の最大長境界）
- small: `DependencyCommandControllerTest`（200 と応答、400/404/409 の Problem Details）
- medium: `DefineDependencyMediumTest`（@Tag("medium") + TestcontainersConfiguration。保存・version 0・アクティビティ・イベント・循環拒否）

## 残課題

- 依存関係の参照・解除（DEPENDENCY_RESOLVED）は本 Issue の範囲外
- 認可（ACT-04 のみ許可）は API Gateway／authorization 側に寄せる方針のため判定しない
