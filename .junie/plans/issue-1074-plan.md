# Issue #1074 UC-SP-016 デイリースクラムを記録する 実装計画

## 対象

- UC-SP-016「デイリースクラムを記録する」（RDRA: AG-04 スプリント実行、BUC-SP-02、ACT-04 開発チーム、優先度 中）
- スプリントに、Sprint Goal に向けた状況・障害・計画調整を記録し、EVT-SP-013「デイリースクラムが記録された」を発行する
- 制約1: 状況は必須。制約2: 状況は 1000 文字以内。前置条件: スプリントが存在すること
- 対象モジュール: `undecided.agiloom.sprintExecution`（バックエンドのみ）

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-04 スプリント実行/03.システム境界/01.ユースケース/UC-SP-016 デイリースクラムを記録する.md`
- 項目辞書（`2_RDRASpec/項目辞書.md`）は AG-01 のみで、AG-04 の定義はない
- 物理データモデル（`2_RDRASpec/物理データモデル.md`）にもスプリント関連の定義がないため、#1067・#1071 と同じく詳細設計 `docs/23 詳細設計書/AG_アジルーム/01 データベース設計/02 テーブルカラム定義/index.md` の「20. daily_scrums」をテーブル構造の正とする

## RDRA 資料間の食い違いと解決

spec の優先順位: 項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様（フィールドの正本にしない）

| # | 論点 | 資料ごとの記述 | 採用 | 根拠 |
|---|------|----------------|------|------|
| 1 | 状況（goal_status）の必須性と長さ | UC: 必須・1000 文字以内。EVT: 任意・2000 文字 | 必須。空白のみ不可。最大 1000 文字 | 項目辞書・物理モデルに定義がないため UC の制約1・2 を採る |
| 2 | 状況・計画調整の列 | 物理モデル（詳細設計）にない | `goal_status TEXT NOT NULL`、`plan_adjustment TEXT` を追加 | UC 基本フロー 3 の入力項目を保存するために欠かせない |
| 3 | team_member_id | 物理モデルで NOT NULL（発言メンバー）。UC は参加者を入力項目にしていない | 記録者（`actorEmployeeId`）を入れる | 物理モデルの NOT NULL を満たし、UC の入力項目は増やさない |
| 4 | 参加者（participant_ids） | EVT・画面では必須。物理モデル・UC にない | 持たない | EVT・画面はフィールドの正本にしない |
| 5 | 昨日の作業・今日の予定 | 物理モデルに TEXT 列がある。UC にない | 任意入力。最大 2000 文字 | 上位資料に長さの定義がないため EVT・画面の値を上限に使う |
| 6 | 障害・計画調整の長さ | 上位資料に定義なし。EVT・画面は 1000 文字 | 最大 1000 文字 | 同上 |
| 7 | 列の型 | 物理モデルは TEXT | 自由記述はすべて TEXT。最大長はアプリ側で `DailyScrum` の定数により検証 | 前例 `spi/Notification.java` の content 列。ADR-002（定数を単一の情報源にする） |
| 8 | scrum_date | 物理モデルで DATE NOT NULL。UC の入力項目にない | システムが `LocalDate.now(clock)` で設定する | SCR-016 の操作は「当日の記録を作成する」 |
| 9 | 日付の一意性 | EVT・画面に「同じ日付の記録は1回のみ」。上位資料に反する記述なし | 同じスプリントに未削除の同じ scrum_date があれば 409。DB にも部分一意インデックス | 下位資料の制約を採用（上位資料と矛盾しない） |
| 10 | 「Sprint Backlog項目（INF-SP-03）に記録を追加」 | UC 基本フロー 5 | `undecided_ag.daily_scrums` に sprint_id 付きで保存し、アクティビティ（INF-SP-07）も記録する | INF-SP-03 の属性には記録を置く欄がない。EVT 処理フロー 1・2 と詳細設計に従う |
| 11 | FK | 物理モデルでは sprints・team_members への FK | 張らず ID 参照 | AGENTS.md「DB の FK 制約もモジュール内に閉じる」。#1067 と同じ扱い |
| 12 | version 列 | 物理モデルにない | `version BIGINT NOT NULL DEFAULT 0` を追加 | AGENTS.md「排他制御は version 列による楽観ロック」 |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| パターン | コマンドパターン（`RecordDailyScrumCommand`・`RecordDailyScrumCommandService`）。応答の再読込は `DailyScrumQueryService` | 記録の追加という状態変更を伴うため。#1067 RegisterImpediment と同じ構成 |
| 配置 | 既存構成どおり internal/command・query・presentation のサブパッケージ、公開型は spi | AGENTS.md は単一 internal パッケージを推奨するが、spec が「既存の実装パターンに従う」と指定しており、sprintExecution の既存 UC はすべてサブパッケージ構成 |
| API | `POST /api/v1/sprints/{sprintId}/daily-scrums`、成功時 200 と記録内容（ID は文字列） | 既存の障害登録 API と同じ |
| 判定順 | 入力検証（400）→ スプリントの存在（404）→ 当日の重複（409）→ 記録の保存 → アクティビティの保存 → `DailyScrumRecorded` → `ActivityRecorded` | 不正な入力・存在しない対象では何も保存・発行しない |
| 同時記録 | アプリの事前確認に加え、DB の部分一意インデックス `uk_daily_scrums_sprint_date` の違反（DataIntegrityViolationException）も 409 | テストプロファイルは Hibernate の DDL 生成で部分インデックスを再現できないため、アプリ側の確認を主にする |
| アクティビティ | 種別 `ActivityType.DAILY_SCRUM_RECORDED` を追加。説明は「デイリースクラムを記録: yyyy-MM-dd」、対象項目なし | EVT-SP-013 処理フロー 2。ActivityType を網羅的に分岐する箇所はなく、activity_type 列は VARCHAR(30) で CHECK 制約もない |
| 権限 | 「記録者は開発チームのみ」はアプリで判定しない | UC 本文に権限の制約がなく EVT・画面にだけある。判定には productDiscovery へのポート追加というモジュール外の変更が必要。同モジュールの #1067・#1071・#1072 と同じく残課題とする |

## Tidy First（振る舞いを変えない整理、3 回）

1. presentation の ID 変換を集約: 5 つのコントローラ（Dependency・ImpedimentCommand・ImpedimentQuery・NotificationCommand・SprintBoardCommand）に重複していた `idOf(String)` を、パッケージプライベートな `Ids.of` にまとめた。新規の `DailyScrumCommandController` も使う
2. command のスプリント存在確認を集約: 7 つのコマンドサービスに重複していた「未削除のスプリントを取得し、なければ `EntityNotFoundException("Sprint not found: " + id)`」を、パッケージプライベートな `Sprints.requireNotDeleted` にまとめた。例外の型とメッセージは同じ。`UpdateSprintCommandService` は `IllegalArgumentException` を投げる別の契約のため対象外
3. `spi/Activity` の書式とコメント: `create` のインデントをファイル内の 2 スペースに揃え、enum に存在しない例（TASK_CREATED 等）を挙げていた activityType のコメントを直した

## 実装内容

- DDL: `backend/src/main/resources/db/migration/ag/V20261211100000__add_daily_scrums_table.sql`
- spi: `DailyScrum`（最大長の定数 5 つ）、`DailyScrumRecorded`（EVT-SP-013）、`ActivityType.DAILY_SCRUM_RECORDED`
- internal: `DailyScrumRepository`（`existsBySprintIdAndScrumDateAndDeletedAtIsNull`）
- command: `RecordDailyScrumCommand`、`RecordDailyScrumCommandService`、`DailyScrumInputs`
- query: `DailyScrumQueryService`
- presentation: `RecordDailyScrumRequest`、`DailyScrumResponse`、`DailyScrumCommandController`、`DailyScrumExceptionHandler`

## テスト（TDD、アサーションは AssertJ のみ）

- small: `RecordDailyScrumCommandServiceTest`（13）、`DailyScrumCommandControllerTest`（11）
- medium: `RecordDailyScrumMediumTest`（8。保存・version 0・最大長・アクティビティ・イベント・同日重複・別スプリント・削除済み・404）
- DDL は一時的な PostgreSQL 16 に適用し、部分一意インデックスと NOT NULL を確認した（テストプロファイルは Flyway を使わないため）

## スコープ外

| 項目 | 除外理由 |
|------|---------|
| 「記録者は開発チームのみ」の権限判定 | 設計判断「権限」を参照 |
| 参加者（participant_ids） | 物理モデル・UC にない |
| 備考・検索・記録一覧と参照（SCR-016 の操作 2・3） | UC-SP-016 の基本フローの外 |
| フロントエンドの SCR-016 画面 | 本 Issue はバックエンドのみ（AG-04 の既存 UC #1067〜#1072 と同じ） |
| スプリントの状態（完了・キャンセル済み）による記録可否 | UC・EVT に規定がない（#1067 と同じ扱い） |
| 項目辞書・物理データモデルへの AG-04 の追記 | 要求外 |

## 残課題

- 「記録者は開発チームのみ」（EVT-SP-013・SCR-016）の判定は、productDiscovery の ScrumTeam メンバー判定ポートを用意したうえで別途対応する
- コミットは TAKT のワークフロー完了後にシステムが行う（spec の分割コミットはこの実行では行わない）
