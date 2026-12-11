# Issue #1085 UC-SR-004 Review議題を設定する 実装計画

## 対象

- UC-SR-004「Review議題を設定する」（RDRA: AG-06 成果適応、BUC-LR-01、ACT-02/03）
- 開始済みの Sprint Review に Review議題（INF-SR-03: 議題名・順序・説明）を順序付きで登録し、EVT-SR-004「Review議題が設定された」を発行する
- 代替フロー 3a（議題の順序の変更）: 並べ替えた一覧を送り直すと、変更後の順序が保存される
- 制約1: Sprint Goalの確認と成果デモは必須議題。制約2: 議題の順序は Review の進行順に従う

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-004 Review議題を設定する.md`
- #1082（UC-SR-001）・#1083（UC-SR-002）の `sprint_reviews` テーブル、`SprintReview` 集約、開始・準備・参照 API を土台にする
- AG-06 は SR 系（成果適応）の定義に従う
- #1084（UC-SR-003）はブランチ `modulith-learning-1084` にあり、このブランチには含まれていない（`git merge-base --is-ancestor` で確認）

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → ユースケース → 画面・イベント属性一覧は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| 1 | 議題の保存先 | 子テーブル `sprint_review_agenda_items` を新設 | 物理モデル（`sprint_reviews`、table 一覧）に議題の保存先がなく、後置条件1に不可欠 |
| 2 | 議題名の必須・長さ | 必須、`VARCHAR(200)`。定数 `ReviewAgenda.TITLE_MAX_LENGTH = 200` | 項目辞書に SR の定義がないため、名称系の既定値（`VARCHAR(200)`）に合わせた。EVT-SR-004 の最大255は採らない |
| 3 | 説明の必須・長さ | 任意、`TEXT`。アプリ側で長さの上限を設けない | 項目辞書の「説明」（`TEXT`）。EVT-SR-004 の最大1000は採らない |
| 4 | 順序 | `display_order INTEGER NOT NULL CHECK (>= 1)`。リクエスト一覧の位置（1 から）を順序にする | INF-SR-03 の「順序（Integer・必須）」。列名は既存の `V20261202110000__add_story_map_tables.sql` に合わせた |
| 5 | 作成日時 | `created_at NOT NULL`。議題を設定し直しても変えない | INF-SR-03 属性6 |
| 6 | 必須議題の判定 | INF-SR-03 にない区分 `agenda_type VARCHAR(20)`（`SPRINT_GOAL_CHECK`・`INCREMENT_DEMO`・`OTHER`）を追加し、区分で判定する | 制約1。議題名やラベルで判定すると ADR-003 に反する |
| 7 | 議題を設定できる状態 | 準備中（PREPARING）・準備完了（PREPARED）。それ以外は 409 | 入口が SR-02（Sprint Review準備画面）。前置条件「Sprint Reviewが開始されていること」。未開始は 404 |
| 8 | 権限 | 対象 Sprint のチームの PO・SM 以外は 403 | UC の関連アクター（ACT-02・ACT-03） |
| 9 | EVT-SR-004 の属性 | `ReviewAgendaSet(agendaId, sprintReviewId, sprintId, title, description, agendaType, displayOrder, setBy, setAt)` を議題1件ごとに発行 | イベント属性一覧の agendaId・sprintReviewId・議題名・説明・設定日時に、#1082・#1083 のイベントと同じく sprintId と操作者を加えた。イベント属性は長さの根拠にしない |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| 設定の意味 | 送った一覧で議題全体を設定し直す。議題名で照合し、既存の議題は ID と作成日時を保って区分・順序・説明を更新、一覧にない議題は削除、新しい議題名は追加 | 「設定」と 3a（並べ替えた一覧の再送）に合う。INF-SR-03 の同一性（SprintReviewID＋議題名）に沿って agendaId を保てる |
| 全削除して入れ直さない | 採らない | Hibernate は削除より先に挿入するため同じ議題名の再送が一意制約に違反し、ID も毎回変わる |
| API | `PUT /api/v1/sprints/{sprintId}/sprint-review/agenda`。200 と `SprintReviewResponse`（末尾に `agendaItems` を追加、順序の昇順） | 全体を置き換える冪等な操作 |
| 区分の受け取り | 区分は文字列で受け取り `ReviewAgendaType.valueOf` で変換する。定義にない値・表示ラベルは 400 | #1084 の役割の受け取りと同じ。既存の例外ハンドラで ProblemDetail の 400 になる |
| 照合の置き場所 | 議題名の重複と必須議題の照合は `SprintReview#setAgenda` に置く（何も変更する前に照合） | 集約の不変条件として、どの呼び出し元からも守られる。#1084 も参加者名の重複を集約側で照合している |
| 判定順 | Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ 議題の照合（400）→ 保存 → イベント発行 | 権限のない操作者に状態を明かさない。状態が不整合なら入力を照合しない |
| 順序の一意制約 | `display_order` には一意制約を付けない | その場の UPDATE で順序を入れ替えると一時的に重複するため |
| 子コレクションの読み込み | `SprintReviewQueryService` で `agendaItems` もコレクションごとに初期化する | 応答の変換はトランザクション外。複数の bag の同時フェッチは Hibernate が拒否する |

## Tidy First（振る舞いを変えない整理、3回）

`modulith-learning-1084` の `SprintReviewCommandSupport` と同じ内容で、開始・準備サービスの共通処理を抽出した（後のマージで衝突しないよう同一内容にした）。各回の後に既存の outcomeAdaptation の small テスト（78件）を変更なしで実行し、すべて成功した。

1. `requireTargetSprint`: 開始・準備サービスの対象 Sprint の取得（404）
2. `requireSprintReview`: 準備サービスの Sprint Review の取得（404）
3. `requireProductOwnerOrScrumMaster`: 開始サービスの PO・SM の検査（403）

## 実装内容

- DDL: `backend/src/main/resources/db/migration/ag/V20261211120000__add_sprint_review_agenda_items_table.sql`
- outcomeAdaptation.spi: `SprintReview`（`agendaItems`・`setAgenda`・`requireAgendaSettable`・`getAgendaItems`）、`ReviewAgenda`、`ReviewAgendaType`、`ReviewAgendaSet`
- outcomeAdaptation.internal: `SetReviewAgendaCommand`、`SetReviewAgendaCommandService`、`SetReviewAgendaRequest`、`SprintReviewCommandController`、`SprintReviewResponse`、`SprintReviewQueryService`、`SprintReviewCommandSupport`（Tidy First）、`StartSprintReviewCommandService`・`PrepareSprintReviewCommandService`（Tidy First）、`SprintReviewExceptionHandler`・`SprintReviewPermissionDeniedException`（Javadoc のみ）
- 対象モジュール外の変更: なし（既存のポート `ReviewTargetSprintQuery`・`ScrumTeamRoleCheck#isProductOwnerOrScrumMaster` で足りる）

## #1084 との衝突

`SprintReviewCommandSupport` と開始・準備サービスの Tidy First は #1084 と同一内容にした。次のファイルは #1084 も変更しているため、マージ時に衝突しうる: `SprintReview.java`（末尾のメソッド）、`SprintReviewCommandController.java`（コンストラクタとエンドポイント）、`SprintReviewResponse.java`（末尾の項目）、`SprintReviewExceptionHandler.java`・`SprintReviewPermissionDeniedException.java`（Javadoc）。

## テスト（アサーションは AssertJ）

- small: `ReviewAgendaTypeTest`、`SprintReviewAgendaTest`、`SetReviewAgendaCommandServiceTest`、`SprintReviewCommandControllerTest`、`SprintReviewQueryControllerTest`
- medium: `SetReviewAgendaMediumTest`（実際の ScrumTeam・Sprint、議題テーブルへの保存、同じ Review での並べ替えと置き換え、参照 API、イベント受信、403・400・404）

## スコープ外

| 項目 | 除外理由 |
|------|---------|
| 代替フロー2a（議題テンプレート） | テンプレートの情報定義がどこにもない。受け入れ条件は基本フロー |
| 3a のドラッグ＆ドロップ、画面 SR-02、登録完了メッセージ | 本 Issue はバックエンドのみ（#1082〜#1084 と同じ）。完了は 200 の応答で返す |
| 議題を個別に削除する API | UC に定義がない。削除は一覧全体の設定で行う |
| 必須議題どうしの順序の強制 | UC に順序の規定がない |
| #1084 のマージ | 本 Issue の対象外 |

## 残課題

- コミット・push・PR 作成は行わない（着地は別途行う）
