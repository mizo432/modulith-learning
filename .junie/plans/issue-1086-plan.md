# Issue #1086 UC-SR-005 Sprint成果を確認する 実装計画

## 対象

- UC-SR-005「Sprint成果を確認する」（RDRA: AG-06 成果適応の UC-SR 系、BUC-LR-01、ACT-01〜05）
- 準備済みの Sprint Review について、Sprint Goal と達成状況（基本フロー2）、完了 Story と未完了 Story（基本フロー3・代替フロー3a）、完成したインクリメント（基本フロー4・代替フロー4a）を参照 API で返す
- 制約1: DoD を満たさない作業を完成インクリメントとして扱わない。制約2: 未完了 Story を完了扱いにしない。制約3: 計画と実際の結果を比較できる

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-005 Sprint成果を確認する.md`
- #1082（UC-SR-001）〜#1085（UC-SR-004）の `SprintReview` 集約、準備内容（デモ対象・未完了項目とその理由）、参照 API を土台にする
- AG-06 は SR 系（成果適応）の定義に従う（UC-MF 系ではない）

## Tidy First（振る舞いを変えない整理、3回）

各回の後に、既存の outcomeAdaptation の small テスト（213件）を変更なしで実行し、すべて成功した。

1. `SprintReview`: `requireAgendaSettable` と `requireParticipantsRegistrable` で重複していた状態判定（準備中または準備完了）を private メソッド `isPreparingOrPrepared()` に抽出し、余分な空行を整えた
2. `SprintReviewQueryController`: 「Sprint Review が見つからなければ 404」の処理を private メソッド `requireSprintReview(Optional, SnowflakeId)` に抽出した（成果確認のエンドポイントでも同じ 404 を使う）
3. `SprintReviewResponse`: `idString` を package-private にし（成果の応答でも ID の文字列化を共有する）、ファイル末尾の `}}` を整形した

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → UC 本文 → EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| 1 | 達成状況の保存 | 保存しない。Sprint Backlog から導いた件数（計画件数・完了件数・未完了件数）で示す | 物理モデル（`sprint_reviews`）に達成状況の列がなく、#1082 でも保存しないと決めた。件数で制約3（計画との比較）を満たす |
| 2 | Sprint Goal の出所 | sprintExecution の `sprint_goals.goal_description`（Sprint ごとに1件）。論理削除済みは未設定として扱う | `sprint_reviews` に Sprint Goal の列がない。INF-SR-01 で Sprint Goal は任意項目のため、未設定は null |
| 3 | 基本フロー8（確認内容の記録）・EVT-SR-005 の発行・準備完了→開催中の遷移（INF-SR-01 状態遷移表） | 実装しない | タスク指示書が「参照系ユースケース。コマンドとクエリを混ぜない（クエリ側に実装する）」と明示しているため、タスク指示書を優先した。参照で状態は変えない |
| 4 | 前置条件「Sprint Review が準備されていること」 | 準備完了（PREPARED）・開催中（IN_PROGRESS）・完了（COMPLETED）で確認できる。未準備・準備中は 409、未開始は 404 | UC 前置条件（UC-SR-002 完了）。既存の状態不整合→409 の規約に合わせた |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `GET /api/v1/sprints/{sprintId}/sprint-review/outcome`。200 と `SprintOutcomeResponse` | 既存の `GET .../sprint-review` は準備前でも 200 を返すため、項目を足すと 409 の前置条件と両立しない。既存の応答も変えずに済む |
| Sprint Goal の照会 | 照会ポート `outcomeAdaptation.spi.ReviewSprintGoalQuery`（実装は `sprintExecution.internal.ReviewSprintGoalQueryImpl`） | spec 規約3「既存の spi クエリサービス（ReviewSprintBacklogQuery 等）のパターン」。既存のポートは、インタフェースを利用側（outcomeAdaptation.spi）に、実装をデータを持つ sprintExecution に置いているため、同じ配置にした |
| Story の単位 | Sprint Backlog 項目。ID（文字列）を返す | 既存のデモ対象・未完了項目の応答（ID だけ）と揃え、spi の record（`ReviewSprintBacklogItem`）を変えずに済む。項目の詳細は既存の Sprint Backlog の参照 API で取れる |
| 完了の判定 | `ReviewSprintBacklogItem.done`（Sprint Backlog 項目が DONE か）を照会時点で使う | 既存の照会ポートが DONE を DoD を満たした項目として扱っている。準備後に完了でなくなった項目は、デモ対象でもインクリメントに含めず未完了 Story に入れる（制約1・2） |
| 未完了の理由 | 準備時（UC-SR-002）に記録した理由を返す。記録がない項目（準備後に完了でなくなった項目）は null | 代替フロー3a。理由を新しく作らない |
| インクリメントがない通知 | `increments` が空のとき `hasIncrement=false` | 代替フロー4a。画面がなくても通知の要否を値で判定できる |
| 分類の置き場所 | 照会結果 `SprintOutcome` が完了・未完了・理由・インクリメントの分類を一度だけ行い、応答はそれを写すだけにする | 件数・一覧・通知の値が同じ分類から作られる |
| 判定順 | ID の変換（400）→ Sprint Review の存在（404）→ 状態（409）→ Sprint Goal・Sprint Backlog の照会 | 前置条件を満たさないときは他モジュールに照会しない |
| 権限 | 検査しない | 関連アクターに ACT-01（従業員）を含む。既存の参照 API にも権限の検査がない |
| 遅延読み込み | 既存の `loadPreparation` でデモ対象・未完了項目をトランザクション内で読み込む | 応答の変換はトランザクションの外で行う |

## 実装内容

- outcomeAdaptation.spi: `ReviewSprintGoalQuery`、`ReviewSprintGoal`（新規）、`SprintReview#requireOutcomeConfirmable`（追加）
- outcomeAdaptation.internal: `SprintOutcome`、`SprintOutcomeResponse`（新規）、`SprintReviewQueryService#findOutcomeBySprintId`（追加、コンストラクタに照会ポート2つを追加）、`SprintReviewQueryController#getSprintOutcome`（追加）、`SprintReviewExceptionHandler`（Javadoc のみ）
- sprintExecution.internal: `ReviewSprintGoalQueryImpl`（新規）
- DDL・Flyway: 変更なし（保存する項目がない）

## テスト（アサーションは AssertJ）

- small: `SprintReviewTest`（成果確認できる状態の判定）、`ReviewSprintGoalQueryImplTest`、`SprintReviewQueryServiceTest`、`SprintReviewQueryControllerTest`（成果の応答、404・400・409）
- medium: `ConfirmSprintOutcomeMediumTest`（実際の Sprint・Sprint Goal・Sprint Backlog、開始・準備 API を通した Sprint Review、準備後に完了でなくなったデモ対象の除外、論理削除済みの Sprint Goal、409・404、参照で状態が変わらないこと）

## スコープ外

| 項目 | 除外理由 |
|------|---------|
| 基本フロー8（確認内容の記録）、EVT-SR-005 の発行、準備完了→開催中の遷移 | タスク指示書が参照系ユースケースとして実装するよう明示している（上記の解決3） |
| 基本フロー5〜7（デモ・議論・フィードバック） | UC-SR-006・UC-SR-007 の範囲 |
| 画面 SR-03 | 本 Issue はバックエンドのみ（#1082〜#1085 と同じ） |
| 達成状況の自由記述の保存 | 物理モデルに列がない（上記の解決1） |
| Story の詳細（作業内容など）の同梱 | ID で返し、詳細は既存の Sprint Backlog の参照 API で取れる |
