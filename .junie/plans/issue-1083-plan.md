# Issue #1083 UC-SR-002 Sprint Reviewを準備する 実装計画

## 対象

- UC-SR-002「Sprint Reviewを準備する」（RDRA: AG-06 成果適応、BUC-LR-01、ACT-02/03/04）
- 準備中（PREPARING）の Sprint Review に、成果（summary）・デモ対象インクリメント・未完了の Sprint Backlog 項目の理由を記録し、状態を準備完了（PREPARED）にして EVT-SR-002「Sprint Reviewが準備された」を発行する
- 制約2: 未完了の項目は理由を記録し、完了と混同しない。制約3: DoD を満たさないものをインクリメントとして扱わない
- 代替フロー 4a（未完了 Story の理由の記録と表示）、5a（デモ対象がない場合の通知と確認）

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-002 Sprint Reviewを準備する.md`
- #1082（UC-SR-001）の `sprint_reviews` テーブル、`SprintReview` エンティティ、開始 API を土台にする
- AG-06 は SR 系（成果適応）の定義に従う（#1082 と同じ）
- Sprint Backlog 項目の正本は `sprintExecution/spi/SprintBacklogItem.java`（状態は `TaskStatus`）、PO/SM・メンバーの正本は `productDiscovery/spi/ScrumTeam.java`

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → ユースケース → 画面・イベント属性一覧は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| 1 | 遷移元の状態 | PREPARING→PREPARED だけを許す。それ以外は 409 | UC 後置条件2、TR-SR-02。開始（UC-SR-001）は PREPARING で作成する |
| 2 | summary の必須・長さ | 任意。アプリ側で長さの上限を設けない | 項目辞書に SR の定義がないため、物理モデル（`summary TEXT NULL`）を正とする |
| 3 | デモ対象・未完了理由の保存先 | 子テーブル `sprint_review_demo_targets`・`sprint_review_incomplete_items` を新設 | 物理モデルに保存先がなく、後置条件1と制約2を満たすのに不可欠 |
| 4 | インクリメント名の長さ | `VARCHAR(200)`・必須。定数 `SprintReviewDemoTarget.INCREMENT_NAME_MAX_LENGTH = 200` | 項目辞書の名称系の既定値に合わせた設計判断（ADR-002 により定数を単一の情報源にする） |
| 5 | 参加者・議題（基本フロー7・8） | 本 Issue では実装しない | UC-SR-003・004 が担う |
| 6 | 開催日時 | 変更しない | 画面資料は正本にしない |
| 7 | 備考 | 扱わない | 画面資料だけにあり、物理モデルに列がない |
| 8 | 編集権限 | チームの PO・SM・メンバー（開発者）以外は 403 | UC の関連アクター（ACT-02/03/04）と SR-02 画面定義の制約1 |
| 9 | DoD | `TaskStatus.DONE` を DoD を満たした項目とみなす | コードに DoD の概念がない |
| 10 | EVT-SR-002 の属性 | `SprintReviewPrepared(sprintReviewId, sprintId, preparedBy, preparedAt, summary, demoTargetIncrementNames)` | #1082 の `SprintReviewStarted` と同じ形。イベント属性は長さの根拠にしない |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| 他モジュールのデータ | ポート `ReviewSprintBacklogQuery`（outcomeAdaptation.spi）を sprintExecution 側で実装し、`ScrumTeamRoleCheck` に `isTeamMember` を追加して productDiscovery 側で実装 | #1082 の前例（`ReviewTargetSprintQuery`・`ScrumTeamRoleCheck`）と同じ。依存は所有側 internal→outcomeAdaptation.spi の一方向 |
| 子エンティティ | `SprintReview` 集約内の単方向 `@OneToMany(cascade = ALL, orphanRemoval = true)`。エンティティは ArchitectureTest の規則に従い spi に置く | 1 回の遷移でまとめて保存でき、集約ルートの version で排他できる |
| 判定順 | Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ Sprint Backlog との照合（400）→ 保存 → イベント発行 | 権限のない操作者に状態を明かさない。状態が不整合なら入力を照合しない |
| 照合 | デモ対象は Sprint の DONE の項目のみ・名前と項目の重複不可。未完了理由は DONE 以外の項目すべてにちょうど 1 件ずつ、空白不可 | 制約2・3、INF-SR-04 の同一性 |
| 代替フロー5a | デモ対象が空で `proceedWithoutDemo` が true でなければ 400（メッセージで通知）。省略は false | 確認なしに空のデモ対象を受け付けない |
| 同時準備 | `OptimisticLockingFailureException` を 409 の ProblemDetail に変換 | 遷移は 1 回だけ（後置条件2）。既存のハンドラは楽観ロックを扱っていなかった |
| 子コレクションの読み込み | `SprintReviewQueryService` の読み取りトランザクション内で初期化してから返す | 応答への変換はコントローラ（トランザクション外）で行う。2 つの List を 1 回でフェッチすると Hibernate が拒否する（MultipleBagFetchException）ため、コレクションごとに読み込む |
| リクエストの必須項目 | `actorEmployeeId`・`demoTargets`・`incompleteItems`、各要素の `incrementName`・`sprintBacklogItemId`・`reason` は必須（400） | 入力不正は 400（spec）。空のリストは許す |

## Tidy First（振る舞いを変えない整理）

- ID 文字列→`SnowflakeId` の変換をコントローラ 2 か所から `RequestIds.of` にまとめた（準備 API が 3 か所目の利用者になるため）
- `SprintReviewPermissionDeniedException` と例外ハンドラの Javadoc を、開始専用の書き方から開始・準備の両方を表す書き方にした

## 実装内容

- DDL: `backend/src/main/resources/db/migration/ag/V20261210160000__add_sprint_review_preparation_tables.sql`
- outcomeAdaptation.spi: `SprintReview`（summary・子コレクション・`prepare`）、`SprintReviewDemoTarget`、`SprintReviewIncompleteItem`、`SprintReviewPrepared`、`ReviewSprintBacklogQuery`、`ReviewSprintBacklogItem`、`ScrumTeamRoleCheck#isTeamMember`
- outcomeAdaptation.internal: `PrepareSprintReviewCommand`、`PrepareSprintReviewCommandService`、`PrepareSprintReviewRequest`、`SprintReviewCommandController`（`POST /api/v1/sprints/{sprintId}/sprint-review/preparation`）、`SprintReviewResponse`（summary・demoTargets・incompleteItems を末尾に追加）、`SprintReviewQueryService`、`SprintReviewExceptionHandler`、`RequestIds`
- sprintExecution（モジュール外の変更）: `ReviewSprintBacklogQueryImpl`。Sprint Backlog の所有側にポートの実装を置くため
- productDiscovery（モジュール外の変更）: `ScrumTeamRoleCheckImpl#isTeamMember`。チームメンバーの所有側にポートの実装を置くため

## テスト（アサーションは AssertJ）

- small: `SprintReviewTest`、`PrepareSprintReviewCommandServiceTest`、`SprintReviewCommandControllerTest`、`SprintReviewQueryControllerTest`、`ScrumTeamRoleCheckImplTest`、`ReviewSprintBacklogQueryImplTest`
- medium: `PrepareSprintReviewMediumTest`（実際の ScrumTeam・Sprint・Sprint Backlog 項目、子テーブルへの保存、参照 API、イベント受信、楽観ロック）

## スコープ外

| 項目 | 除外理由 |
|------|---------|
| 参加者の登録（ステップ7）・議題の登録（ステップ8） | UC-SR-003・004 として別に定義されている |
| 前回 Review のフィードバックの確認（ステップ9） | 元になる INF-SR-05 は UC-SR-007 で作られ、まだ存在しない |
| 開催日時・備考の入力 | 根拠が画面資料だけ |
| 画面 SR-02 | 本 Issue はバックエンドのみ（#1082 と同じ） |
| 既存の ag マイグレーションの状態（V20261210100000 が 2 ファイル） | 本 Issue とは関係しない既存の状態 |

## 残課題

- コミット・push・PR 作成は行わない（着地は別途行う）
