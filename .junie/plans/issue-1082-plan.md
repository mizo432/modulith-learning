# Issue #1082 UC-SR-001 Sprint Reviewを開始する 実装計画

## 対象

- UC-SR-001「Sprint Reviewを開始する」（RDRA: AG-06 成果適応、BUC-LR-01、ACT-02/03、優先度 高）
- 終了済みの Sprint に Sprint Review（INF-SR-01）を作成して状態を「準備中」にし、EVT-SR-001「Sprint Reviewが開始された」を発行する
- 制約1: 終了した Sprint のみ。制約2: 重複作成の防止。制約3: PO または SM のみ実行可
- 基本フロー 3・4（Sprint Goal・計画内容・完了／未完了の確認）と代替フロー 2a（開始済みなら現在の状態を表示）の参照 API を含む

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-001 Sprint Reviewを開始する.md`
- AG-06 には「成果計測・フィードバック適応」（UC-MF 系）と「成果適応」（UC-AD／LR／SR 系）の 2 系統がある。SR 系の UC・INF・EVT はすべて「成果適応」側にあるため、こちらを正本とする
- Sprint 本体は spec では requirementBacklog 側とされているが、実際は `sprintExecution/spi/Sprint.java` にある（状態は PLANNED／ACTIVE／COMPLETED／CANCELLED、teamId は ScrumTeam の ID）
- PO/SM の正本は `productDiscovery/spi/ScrumTeam.java`（poEmployeeId／smEmployeeId）

## RDRA 資料間の食い違いと解決

| # | 論点 | 資料ごとの記述 | 採用 | 根拠（spec の優先順位） |
|---|------|----------------|------|------------------------|
| 1 | 開始時の状態 | UC 後置条件と INF-SR-01 は「準備中」。ステートマシン図は Prepared→InProgress | `PREPARING` | 初期ステータスは項目辞書が正とされるが SR の定義がない。UC が明示する後置条件に従い、INF-SR-01・INF-SR-11 のコードも一致する |
| 2 | 状態列 | docs/23 の sprint_reviews に状態列がない | `status VARCHAR(20) NOT NULL` と INF-SR-11 の 5 値の CHECK を追加 | UC 後置条件を満たすには不可欠。既存の列と構造は変えない |
| 3 | FK sprint_id→sprints.id | 物理モデルでは FK あり | FK は張らず ID 参照。UNIQUE は張る | `sprints` はスキーマ未指定で作られており `undecided_ag` と異なる。AGENTS.md「スキーマ跨ぎの FK は張らない」（#1067 と同じ判断） |
| 4 | 開催日時 | INF-SR-01 は DateTime 必須、物理モデルは DATE NOT NULL、UC に入力なし | DATE 列に、開始した日（Clock の当日）をシステムが設定 | 型は物理モデルが正。UC に入力項目がない |
| 5 | Sprint Goal・達成状況 | INF-SR-01 にあるが物理モデルにない | 保存しない | テーブル構造は物理モデルが正。どちらも任意項目 |
| 6 | summary・feedback・attendees | 物理モデルにあるが本 UC では使わない | DDL には作り、エンティティにはマッピングしない | 構造は物理モデルに従う |
| 7 | version 列 | 物理モデルにない | `version BIGINT NOT NULL DEFAULT 0` を追加 | AGENTS.md「排他制御は version 列による楽観ロック」 |
| 8 | イベント属性 | EVT-SR-001 の定義と属性一覧で項目が異なる | `SprintReviewStarted(sprintReviewId, sprintId, startedBy, startedAt)`、長さ制約は持たない | EVT の属性は項目・長さの根拠にしない。開始者は権限制約を後から追えるよう載せる |
| 9 | 「Sprint が終了している」 | UC は「終了」とだけ記述 | `SprintStatus.COMPLETED` のときだけ開始可。PLANNED・ACTIVE・CANCELLED は 409 | 既存の終了遷移は `Sprint.complete()` のみ。中止は `cancel()` という別遷移 |
| 10 | 4a の「理由」 | UC-SR-001 4a は理由を表示。理由の記録は UC-SR-002 4a | 本 UC では理由を表示しない | 開始時点では理由のデータが存在しない |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| モジュール配置 | `agiloom.outcomeAdaptation` の `spi`（公開型）と単一の `internal`（実装、パッケージプライベート） | UC 複合図の「成果適応モジュール」。AGENTS.md の spi／internal 規約に合わせ、requirementBacklog の構成に倣う |
| 既存スケルトン（`infra/`・`port/` の package-info） | 変更・削除しない | 今回の変更で不要になったものではない |
| 他モジュールのデータ | 検証用ポート 2 つを outcomeAdaptation.spi に定義し、所有側が実装（`ReviewTargetSprintQuery`→sprintExecution、`ScrumTeamRoleCheck`→productDiscovery） | spec が許す OrganizationAvailability の前例。依存は所有側 internal→outcomeAdaptation.spi の一方向で循環しない |
| PO/SM のイベント射影 | 作らない | 目的は検証だけで、テーブルとリスナーの新設は過剰 |
| 権限判定 | アプリで判定し、PO/SM 以外は 403 | Issue の受け入れ条件が権限制約を明示。チームごとの PO/SM は Gateway では判断できない |
| 基本フロー 3・4 の参照 | sprintExecution に `GET /api/v1/sprints/{id}/goal` と `GET /api/v1/sprints/{id}/backlog-items` を追加 | 表示用データは所有者の API から出す。既存のリポジトリメソッドとレスポンス DTO を再利用 |
| 開始 API の応答 | 200 と本文 | 既存 POST（Sprint Goal 設定）と同じ |
| 判定順 | 入力検証（400）→ Sprint の存在（404）→ PO/SM（403）→ 終了済み（409）→ 重複（409）→ 保存 → イベント発行 | 権限のない操作者に Sprint の状態を明かさない |
| 同時開始 | アプリの事前確認に加え、DB の一意制約 `uk_sprint_reviews_sprint` の違反も 409 | 同時に要求が来た場合の最後の防御 |
| レスポンス変換 | `SprintGoalResponse.from`・`SprintBacklogItemResponse.from` を追加し、既存コマンドコントローラと新しい参照コントローラで共有 | 同じ応答形の変換を二重に持たない（`ImpedimentResponse.from` の前例） |

## Tidy First

- 先に行うべき整理はない（refactor コミットなし）

## 実装内容

- DDL: `backend/src/main/resources/db/migration/ag/V20261210140000__add_sprint_reviews_table.sql`
- outcomeAdaptation.spi: `SprintReviewStatus`、`SprintReview`、`SprintReviewStarted`、`ReviewTargetSprint`、`ReviewTargetSprintQuery`、`ScrumTeamRoleCheck`
- outcomeAdaptation.internal: `SprintReviewRepository`、`StartSprintReviewCommand`、`StartSprintReviewCommandService`、`SprintReviewQueryService`、`StartSprintReviewRequest`、`SprintReviewResponse`、`SprintReviewCommandController`（`POST /api/v1/sprints/{sprintId}/sprint-review`）、`SprintReviewQueryController`（`GET` 同パス）、`SprintReviewPermissionDeniedException`、`SprintReviewExceptionHandler`
- sprintExecution: `ReviewTargetSprintQueryImpl`、`SprintGoalQueryService#findBySprintId`、`SprintBacklogItemQueryService#findAllBySprintId`、`SprintGoalQueryController`、`SprintBacklogItemQueryController`、既存例外ハンドラの assignableTypes 追加
- productDiscovery: `ScrumTeamRoleCheckImpl`

## テスト（TDD、アサーションは AssertJ のみ）

- small: `SprintReviewTest`、`SprintReviewStatusTest`、`StartSprintReviewCommandServiceTest`、`SprintReviewCommandControllerTest`、`SprintReviewQueryControllerTest`、`ReviewTargetSprintQueryImplTest`、`ScrumTeamRoleCheckImplTest`、`SprintGoalQueryControllerTest`、`SprintBacklogItemQueryControllerTest`、`SprintBacklogItemQueryServiceTest`
- medium: `StartSprintReviewMediumTest`（実際の ScrumTeam・Sprint、イベント受信、DB の一意制約）

## スコープ外

| 項目 | 除外理由 |
|------|---------|
| 代替フロー 4a の未完了 Story の「理由」の表示 | 理由は UC-SR-002 の 4a で記録されるため、開始時点ではデータがない |
| 進捗のリスク・依存関係の表示 | UC-SP-014（Issue #1072）で扱う |
| 画面（SR-01・SR-02） | 本 Issue はバックエンドのみ（前例 #1066〜#1071 と同じ） |
| Sprint Review の後続の状態遷移（準備完了・開催中・完了） | UC-SR-002・005・013 で扱う |
| outcomeAdaptation の既存スケルトンパッケージの整理 | 今回の変更で不要になったものではない |

## 残課題

- コミットは TAKT のワークフロー完了後にシステムが行う（spec の docs:/test:/feat: の分割コミットはこの実行では行わない）
