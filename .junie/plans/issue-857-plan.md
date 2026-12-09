# Issue #857 UC-DIS-022 Kano質問票を作成する 実装計画

## 対象

- UC-DIS-022「Kano質問票を作成する」（RDRA: AG-01 プロダクトディスカバリー、BUC-DIS-05）
- 作成対象は INF-DIS-10 Kano評価結果（物理テーブル kano_evaluation）。作成後に EVT-DIS-017「Kano質問票が作成された」を発行する
- 入力は要望・機能がある場合の反応（機能的質問）・機能がない場合の反応（非機能的質問）（UC 基本フロー 3）。必須は要望・反応（制約 1）

## 調査結果（2026-12-09）

- productDiscovery に Kano評価の集約は存在しない（新規集約）。親となる要望（Request、undecided_ag.requests）は #848 で実装済み
- RDRA 資料間の食い違い:
  - 質問の必須性: UC 制約 1・EVT-DIS-017 は必須／項目辞書 2.8・物理データモデルは任意（NULL 可）
  - 質問の最大長: 項目辞書 2.8・物理データモデルは TEXT（無制限）／EVT-DIS-017 は最大 1000 文字
  - 質問ID（question_id）: 項目辞書・物理データモデルにある（任意、VARCHAR(50)、形式は要確認）／UC 入力・EVT には無い
  - 質問票名: EVT-DIS-017 にある（必須、最大 500）／UC 入力・項目辞書・物理データモデルに無い
  - 回答数・分類: 項目辞書・物理データモデルは任意（分類は MUST_BE／ONE_DIMENSIONAL／ATTRACTIVE／INDIFFERENT／REVERSE）／INF-DIS-10 は Kanoカテゴリ・評価日時が必須。いずれも UC-DIS-023（Kano評価）で決まる項目
  - UC 制約 2「反応は所定の選択肢から選択」: 回答者の反応（Kano の 5 段階回答）を指すと読める。回答の選択肢を保持する列は物理データモデルに無い
  - EVT-DIS-017 の作成者（creator）: 情報・物理データモデルに無く、先例のイベントにも作成者は含めていない
  - 物理データモデルは version 列あり／productDiscovery の先例（requests 等）は version 列なし

## 設計判断

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | Kano評価は要望に属する。request_id を必須入力とし、存在しない場合は EntityNotFoundException→404 | 必須性は UC 制約 1、関連は物理データモデル（request_id NOT NULL、request への FK） |
| 2 | 機能的質問・非機能的質問は必須（空白のみは未入力扱い）。最大長は設けない（TEXT）。EVT の 1000 文字は桁数の正本にしない | 必須性は UC 制約 1 が正。桁数は項目辞書 2.8 が正 |
| 3 | 質問IDは任意・最大 50 文字（CS-FREE）。形式チェックは行わない（要確認のため）。空白のみは null | 項目辞書 2.8 |
| 4 | 質問票名は持たない | テーブル構造は物理データモデルが正（列が無い）。UC 入力にも無い |
| 5 | 回答数・分類は作成時に入力させず null で保持する（初期値は項目辞書に定義なし）。分類は区分値 enum KanoClassification（spi）で列を定義し、DB は CHECK 制約で値集合を担保する。値の設定は UC-DIS-023 で行う | 初期状態は項目辞書が正。区分値は ADR-003 |
| 6 | UC 制約 2 の「所定の選択肢」は回答者の 5 段階回答の選択肢と解釈し、本 Issue（質問票の作成）では扱わない。回答の取り込みと分類は UC-DIS-023 の範囲 | テーブル構造は物理データモデルが正（回答の列なし） |
| 7 | テーブルは undecided_ag.kano_evaluations（id, request_id, question_id, functional_question, non_functional_question, response_count, classification, created_at, updated_at）。requests への FK（ON DELETE RESTRICT）と request_id のインデックスを張る。response_count は CHECK (>= 0)。version 列なし | 物理データモデル。テーブル名の複数形・id 列名・version 列なし・TIMESTAMP は先例（requests、success_metrics）に倣う |
| 8 | イベント KanoQuestionnaireCreated(kanoEvaluationId, requestId, questionId, functionalQuestion, nonFunctionalQuestion, occurredAt)。作成者・質問票名は含めない | #1〜#7 と整合。EVT の属性一覧は正本にしない。先例 #848／#855 |
| 9 | API は POST /api/v1/kano-evaluations（requestId はボディ）→ 200 + KanoEvaluationResponse。IAE／Bean Validation 違反→400、要望不在→404（いずれも RFC 9457） | 先例 #848（要望：関連課題をボディで指定、404） |

- 長さの制約は KanoEvaluation の定数（QUESTION_ID_MAX_LENGTH=50、CLASSIFICATION_MAX_LENGTH=20）を単一の情報源とする（ADR-002）
- 参照系は対象外。コマンドコントローラが作成結果を返すため KanoEvaluationQueryService#findById のみ用意する
- フロントエンドは対象外
- 項目辞書・物理データモデルへの反映（質問の必須化）は本 Issue では行わず、別途の資料更新で追随させる

## Tidy First

- 新規集約の追加で既存コードの変更は不要。CommandPreconditions（blankToNull／normalizeOptionalText）を再利用する。refactor コミットは作らない

## 実装内容

- spi: KanoEvaluation、KanoClassification、KanoQuestionnaireCreated
- internal: KanoEvaluationRepository、command/CreateKanoQuestionnaireCommand・CreateKanoQuestionnaireCommandService、query/KanoEvaluationQueryService、presentation/CreateKanoQuestionnaireRequest・KanoEvaluationResponse・KanoEvaluationResponseConverter・KanoEvaluationCommandController・KanoEvaluationExceptionHandler（IAE→400、EntityNotFound→404、RFC 9457）
- Flyway: ag/V20261209170000__add_kano_evaluations_table.sql

## テスト（TDD、AssertJ）

- small: CreateKanoQuestionnaireCommandServiceTest（全項目保存・回答数／分類は null・質問ID省略／空白→null・イベント発行・要望不在→404 相当・要望ID必須・機能的質問／非機能的質問の必須（null／空白）・質問ID 50 文字境界）
- medium: KanoEvaluationMediumTest（保存と参照、イベント発行、要望不在）、KanoEvaluationCommandEndpointMediumTest（POST 200・質問欠落 400・質問ID 桁超過 400・要望未指定 400・要望不在 404 Problem Details）

## 検証

- 対象 small／medium、backend small 全体（:backend:test）。マイグレーションは Testcontainers の PostgreSQL に適用して確認
