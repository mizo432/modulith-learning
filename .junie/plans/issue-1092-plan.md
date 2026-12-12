# Issue #1092 UC-SR-011 既存Storyを更新する 実装計画

## 対象

- UC-SR-011「既存Storyを更新する」（RDRA: AG-06 成果適応の UC-SR 系、BUC-LR-01、アクター ACT-02 PO、優先度 高）
- 対応方針が「既存Storyを変更」（`MODIFY_STORY`）に決まったフィードバックについて、PO が既存の Epic・Feature・Story を 1 件以上指定し、項目ごとの変更内容を記録する
- 後置条件: 変更記録（変更履歴）を根拠のフィードバックに紐付けて outcomeAdaptation の中に保存し、EVT-SR-011 を発行する

## 前提

- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-011 既存Storyを更新する.md`
  - AG-06 のもう一方の系統（成果計測・フィードバック適応、UC-MF 系）には SR-011・既存Story の定義がないため、SR 系を正本とした
- #1088（UC-SR-007 記録）・#1089（UC-SR-008 分類）・#1090（UC-SR-009 対応方針の決定）の `ReviewFeedback`・`ReviewFeedbackDisposition` を土台にする
- タスク指示書は「#1088〜#1091 実装済み」を前提にしているが、#1091（UC-SR-010、コミット `71529b4ec`）は本ブランチの HEAD に含まれていない（`git merge-base --is-ancestor` で確認）。UC-SR-011 が依存するのは UC-SR-009 だけなので実装を進める。マイグレーションのバージョンは #1091 の `V20261212130000` とも重ならない `V20261212150000` を使う
- タスク指示書は計画を「docs 配下（既存の計画置き場）」に置くとしているが、既存の計画はすべて `.junie/plans/issue-NNNN-plan.md` にあり、docs 配下に計画ファイルはない。「既存の計画置き場」を優先してここに置いた（#1091 と同じ判断）

## Tidy First（振る舞いを変えない整理）

1. `DecideReviewFeedbackDispositionCommandService` の private メソッド `requireFeedbackOf` を、`SprintReviewCommandSupport.requireFeedbackOf(ReviewFeedbackRepository, SprintReview, SnowflakeId)` へ移した。本 Issue のサービスも同じ検査（フィードバックの存在と対象 Review への所属、なければ 404）を使うためである。内容（メッセージ・判定）は変えていない。#1091 の Tidy と同じ形にして、後で統合するときの差分を小さくした

移動の前後で、本 Issue のテストを除いた outcomeAdaptation の small テストを、テストコードを変えずに実行し、どちらも成功した（件数と結果は実装報告に記録する）。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → UC 本文 → EVT 属性一覧・画面仕様は正本にしない）で決めた。項目辞書・物理データモデルは AG-01 だけを扱っており、変更内容・変更履歴にあたる項目や表はない。使えるのは共通ルール（本文系は TEXT 上限なし、必須項目は空文字不可、区分値は enum）だけである。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | 保存先 | 新しいテーブル `undecided_ag.sprint_review_story_changes`。FK は同じスキーマの `sprint_review_feedbacks(id)` にだけ張る。requirementBacklog の `backlog_items` などには書き込まない | タスク指示書「他モジュールのエンティティ／テーブルへ直接書き込まない」、AGENTS.md（モジュール跨ぎは ID 参照とイベント連携のみ、スキーマを跨ぐ FK は張らない） |
| R2 | 対象項目そのものの更新（UC 基本フロー7「システムが既存Storyを更新する」、後置条件「既存Storyが更新される」） | outcomeAdaptation の中では行わない。変更記録の保存と EVT-SR-011 の発行で連携する。requirementBacklog 側の購読処理は本 Issue では作らない | タスク指示書が直接書き込みを禁じ、連携は「必要ならイベントで」としている。変更内容は自由記述で、構造化された項目へ機械的に反映できない。requirementBacklog に Epic の型がない |
| R3 | 対象の種別 | STORY・FEATURE・EPIC。既存の `ReviewFeedbackRelatedItemType`・`ReviewFeedbackRelatedItem` を再利用する | UC の説明「Epic・Feature・Story」、制約1。EVT-SR-011 の属性（storyId だけ）は正本にしない |
| R4 | 変更内容 | 必須（空白だけは不可）、TEXT・上限なし | 項目辞書の本文系の共通ルール。UC 基本フロー4・代替フロー3a「変更内容を入力する」。EVT-SR-011 の「任意・1000文字」は正本にしない |
| R5 | 変更理由 | フィードバック ID（`feedback_id`）で表し、自由記述の理由欄は持たない | UC 基本フロー5「変更理由にフィードバックを紐付ける」 |
| R6 | イベントの単位 | 対象項目ごとに 1 件発行する | EVT-SR-011 の属性が単一の項目になっている |
| R7 | イベントの属性 | 変更ID、feedbackId、sprintReviewId、sprintId、itemType、itemId、changeContent、changedBy、changedAt | EVT-SR-011 の属性に、既存の EVT-SR-009 と同じく Review・Sprint の ID と種別を加えた |
| R8 | 対象項目の存在確認 | しない。ID が数値であることと、同じ要求の中で（種別, ID）が重複しないことだけを検証する | UC が存在確認の手段を定めていない。Epic の実体がない。#1088 と同じ判断。404 は Sprint Review・Sprint・フィードバックに適用する |
| R9 | Sprint Review の状態 | 確認しない | UC-SR-011 の前置条件は対応方針の決定だけ（#1090 の D7 と同じ） |
| R10 | 対象項目がフィードバックの関連項目に含まれている必要 | 求めない。ReviewFeedback は変更しない | 関連項目は UC-SR-007 で任意（0 件以上）。紐付けは変更記録の feedback_id と項目の組で成り立つ |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `POST /api/v1/sprints/{sprintId}/sprint-review/feedbacks/{feedbackId}/story-changes`。200 と記録した変更の一覧（指定した順） | 既存のコマンド API は 200 を返している。既存の `SprintReviewCommandController` に置き、`SprintReviewExceptionHandler` の Problem Details（RFC 9457）を適用する |
| 集約 | `ExistingStoryChange` を 1 項目 1 行の独立した集約にし、フィードバックを ID で参照する。更新操作は持たない | 変更履歴は追記だけ（制約2）。同じ項目を再び変更したら新しい行を追加し、一意制約は張らない |
| 一括更新 | 1 回の要求の全項目を同じトランザクションで保存する。検証に 1 件でも失敗したら何も保存しない | 代替フロー3a |
| 判定順 | Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403、PO のみ）→ フィードバックの存在と所属（404）→ 対応方針が MODIFY_STORY か（409）→ 入力の照合（400） | 既存の UC-SR-009 と同じ順。権限のない操作者にフィードバックの有無・状態を明かさない |
| 対応方針の判定 | enum 定数 `ReviewFeedbackDispositionType.MODIFY_STORY` で判定する。未決定と他の方針は 409 | ADR-003、タスク指示書「状態不整合は 409」 |
| 現在時刻 | 1 回の要求の全項目に、`Clock` から取った同じ時刻を記録する | タスク指示書「日時は java.time + Clock」 |
| 対応方針・フィードバック | 読むだけで変更しない | UC-SR-009・UC-SR-007 の所有物 |

## 実装内容

- outcomeAdaptation.spi: `ExistingStoryChange`（エンティティ）、`ExistingStoryUpdated`（EVT-SR-011）
- outcomeAdaptation.internal: `ExistingStoryChangeRepository`、`UpdateExistingStoriesCommand`、`UpdateExistingStoriesRequest`、`UpdateExistingStoriesCommandService`、`ExistingStoryChangeResponse`（新規）、`SprintReviewQueryService#findStoryChangesByIds`（追加）、`SprintReviewCommandController#updateExistingStories`（追加）、`SprintReviewCommandSupport#requireFeedbackOf`（Tidy で移動）、`SprintReviewExceptionHandler`・`SprintReviewPermissionDeniedException`（Javadoc のみ）
- Flyway: `db/migration/ag/V20261212150000__add_sprint_review_story_changes_table.sql`

## 未対応・確認事項

- SR-04 画面と完了メッセージ（基本フロー1・2・9）: frontend に Sprint Review の画面も API 呼び出しもないため、本 Issue では API までを実装する
- requirementBacklog による EVT-SR-011 の購読と、対象項目への反映（R2）
- ag のマイグレーションで既存のバージョンが重複している件（`V20261115130000`、`V20261209170000`、`V20261210100000`、`V20261211100000`）は本 Issue の範囲外のため変更していない

## テスト（アサーションは AssertJ）

- small: `ExistingStoryChangeTest`、`ExistingStoryChangeMigrationTest`、`UpdateExistingStoriesCommandServiceTest`、`SprintReviewCommandControllerTest`（応答の形、400・403・404・409）、`SprintReviewQueryServiceTest`（`findStoryChangesByIds`）
- medium: `UpdateExistingStoriesMediumTest`（実際の ScrumTeam・Sprint、決定 API で MODIFY_STORY に決めたフィードバック、DB の行、EVT-SR-011 の受信、変更履歴の追記、`backlog_items` が変わらないこと、403・404・409・400）
- テストは実装の前に作成し、未実装の型によるコンパイルエラーで Red を確認した
