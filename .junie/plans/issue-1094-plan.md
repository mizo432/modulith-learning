# Issue #1094 UC-SR-013 Sprint Reviewを終了する 実装計画

## 対象

- UC-SR-013「Sprint Reviewを終了する」（RDRA: AG-06 成果適応の UC-SR 系、BUC-LR-01、アクター ACT-02 PO・ACT-03 SM）
- 開催中（IN_PROGRESS）の Sprint Review を、対象チームの PO または SM の操作で完了（COMPLETED）にする
- 後置条件: 状態が完了になる、結果が確定して後から参照できる、EVT-SR-013 を発行する

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-013 Sprint Reviewを終了する.md`
- 補助資料: ステートマシン図 TR-SR-04（開催中 → 完了）、INF-SR-01 の状態遷移表、EVT-SR-013 の属性一覧（正本ではない）、物理モデル `docs/23 詳細設計書/AG_アジルーム/01 データベース設計/02 テーブルカラム定義/index.md`（sprint_reviews）
- `2_RDRASpec/項目辞書.md` と `2_RDRASpec/物理データモデル.md` には Sprint Review の定義がない
- 既存Story更新（#1092）と決定事項の記録（#1093）は未マージのため、develop の現行コードを前提にした

## Tidy First（振る舞いを変えない整理）

1. `SprintReview` の「開催中であること」の検査（`requireDemonstrable`・`requireFeedbackRecordable`）を private メソッド `requireInProgress(String operation)` に共通化した。例外の種類とメッセージ（`<操作> while the Sprint Review is in progress: sprint <id> is <status>`）は変えていない。終了（`end`）も同じメソッドで開催中かを検査する
2. `SprintReviewCommandController` のクラス Javadoc に UC-SR-013 を追記した（コメントのみ）。`SprintReviewExceptionHandler` は、終了で使う例外（404・403・409・400）をすでに処理しているため変更していない
3. テストで `ReflectionTestUtils.setField(review, "status", ...)` が重複している点は整理しなかった。開催中へ遷移させる公開操作がない（R3）ため、状態を直接設定する手段はテストごとに必要で、共通のテスト用ヘルパーを作ると既存の多数のテストクラスに変更が広がる。遷移の API ができた時点で、その API を使う形に置き換えるのがよい

整理 1 は、既存の `SprintReviewDemonstrationTest`・`SprintReviewTest`・`DemonstrateIncrementCommandServiceTest`・`RecordReviewFeedbackCommandServiceTest` を変更せずに実行し、すべて成功した（UC-SR-013 のテストと同じ実行）。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | 基本フロー4「Sprint Goal の達成状況と根拠」の記録 | 保存しない。達成状況は既存の成果 API（`GET .../sprint-review/outcome` の件数）で参照する | 物理モデルの sprint_reviews に列がない。基本フロー4 に必須の明記はなく、INF-SR-01 #6 も任意。#1082・#1086 と同じ判断 |
| R2 | 終了の事前条件（フィードバックの記録状況・決定事項） | 状態遷移の妥当性（開催中であること）だけを必須にする。未分類・未評価のフィードバックがあっても拒否しない | UC の前置条件は「ログイン」と「実施中」だけ。代替フロー2a は通知した上で「そのまま終了」も選べる。「未記録のフィードバック」はシステムのデータとして判定できない。spec「UC 定義に明記がない場合は状態遷移の妥当性のみを必須」 |
| R3 | 準備完了から開催中への遷移 | 実装しない | spec の範囲外で、担当 UC が資料によって食い違っている（`.junie/plans/issue-1087-plan.md`） |
| R4 | 終了日時 | 列を追加しない。`updated_at` とイベントの `endedAt` に同じ Clock の時刻を入れる | 物理モデルに列がない。マイグレーションは不要 |
| R5 | イベントの属性 | `SprintReviewEnded(sprintReviewId, sprintId, endedBy, endedAt)`。状態は持たない | 終了後の状態は常に COMPLETED。EVT-SR-013 の属性一覧は正本にしない。`SprintReviewStarted` と同じ形 |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `POST /api/v1/sprints/{sprintId}/sprint-review/completion`、本文 `{"actorEmployeeId":"..."}`。200 と `SprintReviewResponse`（ID は文字列） | 既存の `/preparation`・`/demonstration` と揃え、`SprintReviewCommandController` に置いて Problem Details（RFC 9457）を適用する |
| 状態遷移 | `SprintReview#end(now)` は IN_PROGRESS のときだけ COMPLETED にする。それ以外（NOT_PREPARED・PREPARING・PREPARED・COMPLETED）は `IllegalStateException`（409）で、何も変更しない。判定は enum 定数で行う | TR-SR-04、ADR-003 |
| 権限 | 対象チームの PO または SM（`ScrumTeamRoleCheck.isProductOwnerOrScrumMaster`）。それ以外は 403 | UC-SR-013 制約1 |
| 判定順 | Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409） | 既存の UC-SR-007 と同じ。権限のない操作者に状態を明かさない |
| イベント発行 | 保存の後に1回だけ発行する。拒否したときは発行しない | UC-SR-013 後置条件3 |
| 同時の終了 | version による楽観ロックで競合した側は 409 | 既存の例外ハンドラ |

## 実装内容

- outcomeAdaptation.spi: `SprintReview#end`（追加）、`SprintReviewEnded`（新規）
- outcomeAdaptation.internal: `EndSprintReviewCommand`、`EndSprintReviewRequest`、`EndSprintReviewCommandService`（新規）、`SprintReviewCommandController#endSprintReview`（追加）
- Flyway: なし（status の CHECK 制約は COMPLETED を含み、version 列もある）

## 未対応・確認事項

- 準備完了から開催中への遷移 API がないため、実運用では API だけで開催中の Review を作れない（R3）。テストでは状態を直接設定している
- 決定事項（INF-SR-08）の確認: #1093 が未マージで develop に集約がないため、現行の QueryService（未分類一覧 `GET .../feedbacks/unclassified`、未評価一覧 `GET .../feedbacks/undecided`）で確認できる範囲にとどめた。#1093 マージ後に、決定事項の確認を終了の前提に含めるかを再確認する
- SR-05 画面（frontend）と完了メッセージの表示（基本フロー8）は実装していない
- 終了の通知（EVT-SR-013 の購読）は実装していない

## テスト（アサーションは AssertJ、日時は Clock）

- small: `SprintReviewEndTest`（遷移、4状態での拒否と不変、完了後も成果を確認できる）、`EndSprintReviewCommandServiceTest`（保存、保存後のイベント発行、判定順、権限の照会キー、拒否時に保存・発行しない）、`SprintReviewCommandControllerTest`（200・400・403・404・409）
- medium: `EndSprintReviewMediumTest`（実際の ScrumTeam・Sprint、DB の状態と version、EVT-SR-013 の受信、SM でも終了できる、未分類のフィードバックがあっても終了できる、終了後の参照、403・409・2回目の終了・404）
