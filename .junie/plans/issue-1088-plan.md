# Issue #1088 UC-SR-007 ステークホルダーフィードバックを記録する 実装計画

## 対象

- UC-SR-007「ステークホルダーフィードバックを記録する」（RDRA: AG-06 成果適応の UC-SR 系、BUC-LR-01）
- 開催中の Sprint Review で、ステークホルダーからのフィードバック（内容・発言者・記録日時）を記録し、関連する Story・Feature・Epic（任意・複数）、補足、添付資料の参照を紐付ける
- 後置条件: Reviewフィードバック（INF-SR-05）を Sprint Review に紐付けて保存し、EVT-SR-007 を発行する

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-007 ステークホルダーフィードバックを記録する.md`
- #1082（UC-SR-001）〜#1086（UC-SR-005）の `SprintReview` 集約、参加者（INF-SR-02）、照会ポート（`ReviewTargetSprintQuery`・`ScrumTeamRoleCheck`）を土台にする
- AG-06 は SR 系（成果適応）の定義に従う（UC-MF 系ではない）
- #1087（UC-SR-006 デモ記録）は本ブランチに未マージ。タスク指示書が「既存の最新」とする `V20261211143000` は #1087 のブランチにだけあるため、それと重複しない `V20261211160000` を使う

## Tidy First（振る舞いを変えない整理、3回）

各回の後に、変更前の outcomeAdaptation の small テスト（233件）を変更なしで実行し、すべて成功した。

1. `SprintReviewQueryService`: 遅延読み込みのコレクションを初期化する private メソッド `loadPreparation` を `loadCollections` に改名し、Javadoc を実際の対象（デモ対象・未完了項目・Review議題）に合わせた（準備内容だけでなく議題も読み込んでおり、名前と処理が合っていなかった）
2. `SprintReview`: import の並びを整えた（`CascadeType` が `Enumerated` の後にあった）
3. `SprintReviewPermissionDeniedException`: Javadoc の列挙を UC の番号順（参加者登録 UC-SR-003 → 議題設定 UC-SR-004）に並べ替えた

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → UC 本文 → EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | 保存先 | 新しいテーブル `sprint_review_feedbacks`（と関連・添付の子テーブル）に保存する。既存列 `sprint_reviews.feedback` は使わず、削除もしない | 物理モデルの列は TEXT 1列で、複数件、発言者・日時、複数の関連付け（制約2）を表せない。INF-SR-05 は独自 ID を持ち、DDD モデル候補でも独立した集約（AG-LR-05） |
| R2 | 内容の長さ | TEXT・上限なし。必須で、空白のみは不可 | 項目辞書の「内容」が TEXT 無制限。EVT 属性一覧の 1000 文字は正本にしない |
| R3 | 発言者 | VARCHAR(100)・必須（`ReviewFeedback.SPEAKER_MAX_LENGTH`） | 項目辞書の氏名・報告者 VARCHAR(100)、既存の `ReviewParticipant.NAME_MAX_LENGTH`。EVT 属性一覧の 255 文字は正本にしない |
| R4 | 記録できる状態 | 開催中（IN_PROGRESS）だけ。それ以外は 409 | UC 前置条件「Sprint Reviewが実施中であること」 |
| R5 | 関連付け | 種別（STORY/FEATURE/EPIC）と ID の組を 0 件以上。同じ組の重複は 400 | UC 制約1・2 を INF-SR-05 の「関連Story（単一）」より優先した |
| R6 | 補足情報 | `supplement TEXT`、任意 | UC 基本フロー6 |
| R7 | 添付資料 | 参照（URL またはパスの文字列）を 0 件以上。ファイル本体のアップロードは扱わない。空白の参照は 400 | INF-SR-05 の型が「String 添付資料のパス」、UC 代替フロー5a に URL も含まれる |
| R8 | 日時 | `Clock` の現在時刻を `recorded_at` に記録する | spec「現在時刻は Clock 経由」、INF-SR-05 の作成日時 |
| R9 | 権限（関連アクター） | 対象チームの PO・SM、または Review 参加者に役割 STAKEHOLDER で登録された従業員（従業員 ID が操作者と一致）だけ。それ以外は 403 | UC 本文・UC 複合図では ACT-05 =「ステークホルダー」。Issue の「トラッキング担当」はシステム上の役割として判定できないため UC 本文を採った |
| R10 | 分類（INF-SR-12） | 本 Issue では持たない | UC-SR-008 の範囲 |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `POST /api/v1/sprints/{sprintId}/sprint-review/feedbacks`。200 と `ReviewFeedbackResponse` | 既存のコマンド API は 200 を返している。コマンドは既存の `SprintReviewCommandController` に置き、`SprintReviewExceptionHandler` の Problem Details を適用する |
| 集約 | `ReviewFeedback` を `SprintReview` とは別の集約にし、`sprint_review_id` で参照する | 複数の参加者が同時に記録しても `SprintReview` の version を競合させない |
| 関連・添付 | `@ElementCollection`＋`@OrderColumn` の子テーブル | 指定した順序を保ち、行ごとに一意制約・CHECK を張れる |
| 関連先の存在確認 | しない。ID が数値であること・重複がないことだけを検証する | UC が存在確認を求めていない。Epic のエンティティはコード上にない |
| 判定順 | Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ 入力の照合（400） | 既存の議題設定・参加者登録と同じ。権限のない操作者に状態を明かさない |
| 入力の検証 | Request の Bean Validation に加え、`ReviewFeedback.record` でも必須・上限・重複を検証する | サービスを直接呼んだ場合も不変条件を守る |
| 遅延読み込み | `SprintReviewQueryService#findFeedbackById` が関連・添付をトランザクション内で読み込む | 応答の変換はトランザクションの外で行う |

## 実装内容

- outcomeAdaptation.spi: `ReviewFeedback`、`ReviewFeedbackRelatedItem`、`ReviewFeedbackRelatedItemType`、`ReviewFeedbackRecorded`（新規）、`SprintReview#requireFeedbackRecordable`（追加）
- outcomeAdaptation.internal: `ReviewFeedbackRepository`、`RecordReviewFeedbackCommand`、`RecordReviewFeedbackRequest`、`RecordReviewFeedbackCommandService`、`ReviewFeedbackResponse`（新規）、`SprintReviewQueryService#findFeedbackById`（追加）、`SprintReviewCommandController#recordReviewFeedback`（追加）、`SprintReviewExceptionHandler`・`SprintReviewPermissionDeniedException`（Javadoc のみ）
- Flyway: `db/migration/ag/V20261211160000__add_sprint_review_feedbacks_tables.sql`

## 未対応・確認事項

- 準備完了 → 開催中（IN_PROGRESS）へ遷移させる API がまだない。本 API は前置条件どおり開催中のときだけ記録できるため、遷移が実装されるまで実際の利用では到達できない（#1087 と同じ）。テストでは状態を直接設定している
- ag のマイグレーションでバージョン `V20261211100000` が 2 ファイルで重複している。本 Issue の範囲外のため変更していない

## テスト（アサーションは AssertJ）

- small: `ReviewFeedbackTest`、`SprintReviewTest`（記録できる状態の判定）、`RecordReviewFeedbackCommandServiceTest`、`SprintReviewCommandControllerTest`（応答の形、400・403・404・409）、`SprintReviewQueryServiceTest`（`findFeedbackById`）
- medium: `RecordReviewFeedbackMediumTest`（実際の ScrumTeam・Sprint、参加者登録 API で登録したステークホルダー、3 テーブルへの保存、EVT-SR-007 の受信、403・409・404・400、`sprint_reviews.feedback` を使わないこと）
