# Issue #839 UC-DIS-004 Product Goalを作成する 実装計画

## 対象

- UC-DIS-004「Product Goalを作成する」（RDRA: AG-01 プロダクトディスカバリー）
- 作成対象は INF-DIS-02 Product Goal、作成後に EVT-DIS-003「Product Goalが作成された」を発行する

## 調査結果（2026-12-07）

- ProductGoal のコードは存在しない（新規）。同一モジュール productDiscovery の Product Vision 一式（UC-DIS-001 #836、UC-DIS-002 #837）を先例とする
- UC-DIS-004: 前置条件はログインのみ。制約は「プロダクト目標、期間は必須入力」「目標は1000文字以内」。後置条件で EVT-DIS-003 を発行
- INF-DIS-02（03.情報属性）: id、目標名（必須）、目標説明（必須）、開始期間（必須）、終了期間（必須）、状態（必須）、作成日時、更新日時、作成者・更新者（任意）。関連は「多対1 Product Vision（複数のProduct Goalは1つのProduct Visionに属する）」「1対多 Product Goalと成功指標（INF-DIS-12）」
- ステートマシン図_プロダクトゴール: NotSet →（UC-DIS-004）→ InProgress →（UC-DIS-005）→ Achieved／Cancelled
- EVT-DIS-003 イベント属性一覧: 目標、期間開始日、期間終了日、状態、関連指標（任意）
- 2_RDRASpec の項目辞書・物理データモデル: product_goal に product_vision_id（NOT NULL・FK）、start_date ≦ end_date の CHECK

## RDRA 間の食い違いと判断（coordinator 承認済み）

Product Vision の先例と同じく、03.情報属性の INF と UC 記述を優先する。

| # | 論点 | 食い違い | 判断 | 根拠（優先した資料） |
|---|------|----------|------|----------------------|
| 1 | Visionとの関連 | — | リクエストに productVisionId を必須で受け、Vision が無ければ EntityNotFoundException（API では 404）。同一スキーマ内のため FK（product_goals → product_visions）を張る。Vision の状態による制約は設けない | INF-DIS-02 の関連「多対1」、物理データモデルの FK。404 の扱いは #837 と同じ |
| 2 | 項目と最大長 | 項目辞書は title VARCHAR(200)・description 任意、EVT-DIS-003 は 2000 文字 | title（目標名）・description（目標説明）とも必須、最大長はともに 1000 文字（TEXT 列） | INF-DIS-02（両方必須）、UC-DIS-004 制約「目標は1000文字以内」 |
| 3 | 期間 | EVT-DIS-003 は「開始日は今日以降」「終了日 > 開始日」 | startDate・endDate 必須、startDate ≦ endDate。違反は IllegalArgumentException（400）。DB にも CHECK 制約 | 項目辞書・物理データモデル（CHECK start_date <= end_date） |
| 4 | 状態 | 項目辞書は POSTPONED・初期値 NOT_SET | enum ProductGoalStatus { NOT_SET, IN_PROGRESS, ACHIEVED, CANCELLED }。作成時は IN_PROGRESS で登録 | ステートマシン図（英語名と、UC-DIS-004 が 未設定→進行中 の遷移であること）。作成時に遷移先状態で登録する点は #836（PUBLISHED）の先例 |
| 5 | イベント・対象範囲 | 依頼では EVT-DIS-004 とあるが、EVT-DIS-004 は「更新された」 | 作成イベントは EVT-DIS-003 として ProductGoalCreated(productGoalId, productVisionId, title, description, startDate, endDate, status, occurredAt)。関連指標（INF-DIS-12）・作成者／更新者は対象外 | UC-DIS-004 後置条件、イベント一覧。作成者はコマンドにアクター情報が無い（先例どおり） |
| 6 | テーブル名 | 物理データモデルは product_goal（単数） | undecided_ag.product_goals | Product Vision の先例（product_visions） |

## Tidy First

- 既存コードは触らない（新規クラスの追加のみ）ため、事前の整理は不要

## 実装内容

- spi: ProductGoal（エンティティ、最大長定数 TITLE_MAX_LENGTH／DESCRIPTION_MAX_LENGTH）、ProductGoalStatus、ProductGoalCreated
- internal: ProductGoalRepository
- internal/command: CreateProductGoalCommand（@Data @Builder）、CreateProductGoalCommandService（checkNonEmpty＋最大長＋期間チェック→IAE、Vision 不在→EntityNotFoundException、Clock・SnowflakeIdGenerator・ApplicationEventPublisher）
- internal/query: ProductGoalQueryService#findById
- internal/presentation: CreateProductGoalRequest（@NotBlank／@Size／@NotNull）、ProductGoalResponse、ProductGoalResponseConverter、ProductGoalCommandController、ProductGoalExceptionHandler（RFC 9457。IAE→400、ISE→409、EntityNotFoundException→404）
- API: POST /api/v1/product-goals → 200 + ProductGoalResponse（作成後にクエリサービスで再読込）
- Flyway: ag/V20261207180000__add_product_goals_table.sql

## テスト（TDD、AssertJ のみ）

- small: CreateProductGoalCommandServiceTest（全項目保存・状態 IN_PROGRESS・イベント発行・必須チェック・1000文字境界・期間の前後関係（同日は可）・Vision 不在で EntityNotFoundException）
- medium: ProductGoalMediumTest（保存と参照、イベント発行、Vision 不在で作成不可）

## 検証

- 対象 small／medium、backend small 全体（develop 時点 2919 件＋新規分）
- 着地前に origin/develop をマージして再検証
