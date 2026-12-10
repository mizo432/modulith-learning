# Issue #1071 UC-SP-013 通知を送信する 実装計画

## 対象

- UC-SP-013「通知を送信する」（RDRA: AG-04 スプリント実行、BUC-SP-04、ACT-02/03/04、優先度 高、SCR-015）
- Sprint Board で選択した Sprint Backlog項目について、通知先・通知内容・通知種類（メンション／担当変更／期限／判断待ち）を指定して
  通知（INF-SP-06）を登録し、EVT-SP-011「通知が送信された」を発行する
- 代替フロー 4a／制約1: 通知先・通知内容は必須。制約2: 通知種類は 4 種類から選択

## 前提

- ブランチ `modulith-learning-1071` を origin/develop（#1066〜#1070 マージ済み）から作成
- コマンド／クエリ／プレゼンテーションの構成は #1066（MoveSprintBacklogItem）・#1067（RegisterImpediment）・#1070（DefineDependency）に倣う

## 調査結果（2026-12-10）

- `spi/Notification`（`notifications`）、`spi/NotificationType`（MENTION / ASSIGNEE_CHANGE / DUE_DATE / AWAITING_DECISION）、
  `internal/NotificationRepository` は既にあるが未使用。
  - `@GeneratedValue(strategy = IDENTITY)` が付いており、Snowflake ID 規約に反する
  - `@Table` にスキーマ指定が無く、AG 側の Flyway マイグレーションも無い
    （`db/migration/nt` の `undecided_nt.notifications` は通知（NT）領域の別テーブル）
  - 楽観ロック用の version 列が無い。タイトル・内容・種別の長さがリテラル直書き（ADR-002 違反）
  - `NotificationType` に日本語ラベルが無い（ADR-003: ラベルはアプリ側 enum で対応付ける）
- 項目辞書（2_RDRASpec）は AG-01 のみで、通知の定義は無い。
  詳細設計 `docs/23 詳細設計書/AG_アジルーム/01 データベース設計/02 テーブルカラム定義/index.md` の
  「34. notifications」をテーブル構造の正とする
- 情報属性（`通知属性一覧.md`）は `project_id`（UUID）、EVT-SP-011 はタイトル最大 255・内容最大 2000・`sender_id` を持つ
- DDDモデル候補「通知の扱い」: 通知はドメインイベントを基に生成する副産物（Side Effect）として扱う
- UC の外部システムは「-」。メール・プッシュ等の配信手段は AG-04 の RDRA に定義が無い

### RDRA 資料間の食い違いと解決

| 論点 | 資料ごとの記述 | 採用 | 根拠（優先順位） |
|------|----------------|------|------------------|
| テーブル構造 | 情報属性: project_id（UUID）。DB 設計: product_id（BIGINT）・deleted_at あり | DB 設計の `notifications`（recipient_id, product_id, title, content, type, is_read, created/updated/deleted_at） | 2. テーブル構造は物理データモデルが正 |
| FK | DB 設計: recipient_id → team_members.id、product_id → products.id | FK は張らず ID 参照にする | products は productDiscovery、チームメンバーは別モジュールの管理対象。AGENTS.md「FK 制約もモジュール内に閉じる」 |
| product_id の値 | UC: 入力項目に無い | 対象スプリントの productId を設定する | 2. 物理モデルで NOT NULL。スプリントが所属プロダクトを持つ |
| タイトルの長さ | DB 設計: VARCHAR(200)。既存エンティティ: 200。EVT-SP-011: 最大 255 | 最大 200 文字（定数 `Notification.TITLE_MAX_LENGTH`） | 1. 項目辞書に定義が無いため物理モデル・既存実装の値。4. EVT 属性は長さの根拠にしない |
| 内容の長さ | DB 設計: TEXT。既存エンティティ: 2000 | 最大 2000 文字（定数 `Notification.CONTENT_MAX_LENGTH` でアプリ側が検証）、列は物理モデルどおり `TEXT` | 1. 項目辞書に定義が無いため長さは既存実装の値を維持（EVT の 2000 とも一致するが根拠にはしない）。2. 列の型はテーブル構造として物理モデルが正 |
| 種別コードの長さ | DB 設計: VARCHAR(20)。既存エンティティ: 30 | 最大 20 文字（定数 `Notification.TYPE_MAX_LENGTH`） | 2. 物理モデルが正（最長の AWAITING_DECISION は 17 文字） |
| タイトルの入力 | UC: 入力は通知先・通知内容・通知種類のみ。DB 設計: title NOT NULL | 画面入力にせず、システムが「【種別ラベル】作業内容」で生成し最大長で切り詰める。作業内容が未設定・空白なら「【種別ラベル】Sprint Backlog項目 {ID}」 | 3. 必須入力は UC が正（タイトルは入力項目でない）。2. 列は NOT NULL なので生成して埋める |
| 通知先・通知内容の必須 | UC 制約1: 必須。SCR-015 画面属性: 通知対象は任意 | 必須（未入力は 400） | 3. UC が明示。4. 画面仕様は根拠にしない |
| 送信者 | EVT-SP-011: sender_id。DB 設計: 列なし | 列は追加せず、イベント（`NotificationSent.senderId`）にのみ載せる | 2. テーブル構造は物理モデルが正。履歴はイベント発行ログで担保（AGENTS.md） |
| version 列 | DB 設計に無い | `version BIGINT NOT NULL DEFAULT 0` を追加 | AGENTS.md「排他制御は version 列による楽観ロックを前提」 |

## 通知の実装範囲（判断）

- 本リポジトリの AG-04 RDRA に外部の配信手段（メール・プッシュ）の定義は無く、UC の外部システムも「-」。
  そのため「送信」は **通知の記録（受信者ごとの通知行、既読フラグ false）と EVT-SP-011 の発行** までとする。
  記録した通知はアプリ内通知として受信者が参照・既読化する前提（`markAsRead` は既存）。
- メール等の外部配信は、EVT-SP-011（`NotificationSent`）を通知（NT）領域などが購読して行う想定で、本 Issue の範囲外。
  イベントは Spring Modulith のイベント発行ログに永続化されるため、後から購読側を足せる。

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | `POST /api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/notifications`。body は `recipientIds`（必須・1件以上、文字列ID）・`content`（必須）・`notificationType`（必須）・`actorEmployeeId`（必須、送信者）。応答 200 で登録した通知の一覧（ID は文字列） | 「通知を送信する項目を選択」→ パスの項目。既存 API の 200 応答に合わせる |
| 2 | 通知先が複数なら受信者ごとに 1 行登録し、受信者ごとに `NotificationSent` を発行する。重複した通知先は 1 件にまとめる（指定順を保つ） | テーブルは recipient_id 単一列、EVT-SP-011 は通知ID・通知先ごと |
| 3 | 通知内容が空白のみの場合も未入力として 400 | UC 4a「必須項目が未入力」 |
| 4 | スプリント不在・削除済み、項目不在・削除済み・別スプリント所属は 404 | #1066/#1070 の存在判定に倣う |
| 5 | 通知先ユーザーの存在確認は行わない | 従業員は他モジュール管理。既存 UC（担当者・actorEmployeeId）も ID 参照のみ。EVT の制約は根拠にしない |
| 6 | アクティビティは記録しない | UC・後置条件に記載なし。ActivityType にも通知の区分が無い |
| 7 | `NotificationType` に日本語ラベル（メンション／担当変更／期限／判断待ち）を持たせ、タイトル生成に使う | ADR-003 |
| 8 | 区分値が不正な文字列の場合は 400（HttpMessageNotReadableException） | 既存ハンドラ |
| 9 | 日時は `Clock` 経由の `LocalDateTime.now(clock)` | 共通規約 |
| 10 | 新規コントローラ `NotificationCommandController`、例外ハンドラ `NotificationExceptionHandler`（RFC 9457、400/404）。本 UC に 409 となるルール違反は無いため 409 の変換は持たない | Dependency の構成に倣う |
| 11 | コントローラと参照サービスの Bean 名を `sprintNotificationCommandController` / `sprintNotificationQueryService` と明示する | 通知（NT）領域 `undecided.notification.internal` に同名クラスがあり、既定の Bean 名が衝突してアプリケーションコンテキストが起動しない（medium テストで確認） |

## Tidy First（refactor:、振る舞いを変えない）

- `Notification` から `@GeneratedValue(IDENTITY)` を外す（ID はアプリ側で Snowflake 採番。現状どこからも保存していない）
- `@Table(schema = "undecided_ag")` を付ける
- タイトル・内容・種別の長さを定数 `TITLE_MAX_LENGTH` / `CONTENT_MAX_LENGTH` / `TYPE_MAX_LENGTH` にする（ADR-002。種別は物理モデルの 20 に揃える）

## 実装内容

- DB: `V20261210120000__add_sprint_notifications_table.sql`（`undecided_ag.notifications`、CHECK、インデックス。FK なし）
- spi: `Notification` に version、`NotificationType` にラベル、`NotificationSent` イベント（EVT-SP-011）
- internal/command: `SendNotificationCommand`、`SendNotificationCommandService`
- internal/query: `NotificationQueryService#findAllById`
- internal/presentation: `SendNotificationRequest`、`NotificationResponse`、`NotificationCommandController`、`NotificationExceptionHandler`

## テスト（TDD、アサーションは AssertJ のみ）

- small: `SendNotificationCommandServiceTest`（登録内容・product_id・タイトル生成と切り詰め・複数通知先と重複除去・イベント、
  入力不足・空白内容・最大長境界で IllegalArgumentException、スプリント／項目の不在・削除済み・別スプリントで EntityNotFoundException）
- small: `NotificationTypeTest`（ラベル）
- small: `NotificationCommandControllerTest`（200 と応答、400/404 の Problem Details）
- medium: `SendNotificationMediumTest`（@Tag("medium") + TestcontainersConfiguration。保存・version 0・未読・イベント）

## 残課題

- 外部配信（メール・プッシュ）、通知一覧・既読化 API は本 Issue の範囲外
- 認可（ACT-02/03/04 のみ許可）は API Gateway／authorization 側に寄せる方針のため判定しない
