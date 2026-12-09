# Issue #858 UC-DIS-023 Kano評価を実施する 実装計画

## 対象

- UC-DIS-023「Kano評価を実施する」（RDRA: AG-01 プロダクトディスカバリー、BUC-DIS-05）
- 更新対象は INF-DIS-10 Kano評価結果（物理テーブル kano_evaluation、実装は undecided_ag.kano_evaluations）。更新後に EVT-DIS-018「Kano評価が完了した」を発行する
- Kano質問票（#857 / UC-DIS-022 で作成した Kano評価）に対する回答を収集し、品質カテゴリ（INF-DIS-14 Kanoカテゴリ）に分類する

## 調査結果（2026-12-09）

- #857 で集約 KanoEvaluation（spi）、区分値 KanoClassification、テーブル kano_evaluations（response_count・classification は NULL 可、CHECK 制約あり）、POST /api/v1/kano-evaluations が実装済み。本 Issue は既存集約の更新として実装でき、テーブル変更は不要
- RDRA 資料間の食い違い:
  - 回答（機能あり回答／機能なし回答）: EVT-DIS-018 にある（好き, 仕方ない, 中立, 嫌い, 嫌悪）／物理データモデル・項目辞書に回答を保持する列は無い（response_count と classification のみ）
  - 回答の選択肢: EVT-DIS-018 の 5 値は Kano モデルの標準的な 5 段階回答（好き／当然／何とも感じない／仕方ない／嫌だ）と一致しない（「嫌い」「嫌悪」が重複気味で「当然」が無い）
  - 回答数: 項目辞書は任意・0 以上・上限は要確認／EVT-DIS-018 属性一覧は必須、EVT-DIS-018 本体は任意
  - 評価日時: INF-DIS-10 にある（必須）／物理データモデルに列が無い
  - 評価者（evaluator）: EVT-DIS-018 にある／情報・物理データモデルに無く、先例のイベントにも行為者は含めていない
  - 質問票ID（questionnaireId）: EVT-DIS-018 にある／本実装では Kano評価の ID が質問票 ID に当たる
  - 状態: INF-DIS-10 の状態遷移（評価済み→更新済み、いずれも UC-DIS-023 がトリガー）は再評価を許す。状態列は物理データモデルに無い

## 設計判断

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | 対象の Kano評価（質問票）をパスで指定し、存在しない場合は EntityNotFoundException→404 | UC 前置条件「Kano質問票が既に存在すること」 |
| 2 | 入力は回答の一覧（1 件以上必須）。各回答は機能的質問への回答・非機能的質問への回答の対で、いずれも必須・所定の選択肢から選ぶ | 必須性は UC 制約 1、選択肢制限は UC 制約 2 |
| 3 | 回答の選択肢は区分値 enum KanoAnswer（spi）：LIKE（好き）／EXPECT（当然）／NEUTRAL（何とも感じない）／TOLERATE（仕方ない）／DISLIKE（嫌だ）。EVT-DIS-018 の 5 値は正本にせず Kano モデル標準の 5 段階を採る | 選択肢は UC 制約 2 で「所定」とのみ定義。EVT の値集合は Kano の評価表と対応が取れないため |
| 4 | 回答そのものは永続化しない。回答数（収集した回答の件数）と分類のみを kano_evaluations に保存する | テーブル構造は物理データモデルが正（回答の列なし） |
| 5 | 各回答は Kano 評価表で分類する（行＝機能的回答、列＝非機能的回答）。矛盾回答（Questionable：好き×好き、嫌だ×嫌だ）は分類の集計から除く。全回答が矛盾回答の場合は分類できないため IllegalArgumentException→400 | 分類は Kano モデルの評価表。値集合（MUST_BE 等 5 値）に Questionable は無い（物理データモデル） |
| 6 | Kano評価の分類は最頻値。同数の場合は Kano の推奨順 M > O > A > I に R を加えた MUST_BE > ONE_DIMENSIONAL > ATTRACTIVE > INDIFFERENT > REVERSE で決める | Kano モデルの慣行（不満解消の重要度順） |
| 7 | 回答数は今回収集した回答の件数（矛盾回答を含む）で上書きする。再評価は許し、回答数・分類・更新日時を上書きする（409 となる状態不整合は無い） | INF-DIS-10 の状態遷移（評価済み→更新済み）。回答を保持しないため累積はできない（#4） |
| 8 | 評価日時は列を追加せず updated_at で表す | テーブル構造は物理データモデルが正（列が無い） |
| 9 | 回答の件数に上限は設けない | 項目辞書 2.8（上限は要確認） |
| 10 | イベント KanoEvaluationCompleted(kanoEvaluationId, requestId, responseCount, classification, occurredAt)。評価者・個々の回答は含めない | #4・#7 と整合。先例 #857（作成者を含めない） |
| 11 | API は POST /api/v1/kano-evaluations/{kanoEvaluationId}/evaluate → 200 + KanoEvaluationResponse。Bean Validation 違反・不正な選択肢・IAE→400、Kano評価不在→404（RFC 9457） | 先例 #857・UpdateHypothesis（パスの ID は文字列で受けて変換） |

- 分類ロジックはドメイン（spi）に置く：KanoClassification.classify(functional, nonFunctional)（矛盾回答は Optional.empty）、KanoEvaluation#evaluate(responses, evaluatedAt)
- フロントエンドは対象外
- 項目辞書・EVT-DIS-018 への反映（回答の選択肢、評価者の扱い）は本 Issue では行わず、別途の資料更新で追随させる

## Tidy First

- 既存集約への振る舞い追加のみで、既存コードの整理は不要。refactor コミットは作らない

## 実装内容

- spi: KanoAnswer、KanoResponse（回答の対の値オブジェクト）、KanoClassification#classify、KanoEvaluation#evaluate、KanoEvaluationCompleted
- internal: command/ConductKanoEvaluationCommand・ConductKanoEvaluationCommandService、presentation/ConductKanoEvaluationRequest（KanoResponseRequest を内包）・KanoEvaluationCommandController（エンドポイント追加）
- Flyway: 変更なし

## テスト（TDD、AssertJ）

- small: KanoClassificationTest（評価表 25 通り）、KanoEvaluationTest（最頻値・同数の優先順・矛盾回答の除外・全件矛盾・空・再評価の上書き）、ConductKanoEvaluationCommandServiceTest（保存・イベント発行・Kano評価不在・回答なし・回答の欠落）
- medium: KanoEvaluationConductMediumTest（保存と参照、イベント発行、不在）、KanoEvaluationConductEndpointMediumTest（POST 200・回答なし 400・回答欠落 400・不正な選択肢 400・全件矛盾 400・不在 404 Problem Details）

## 検証

- 対象 small／medium、backend small 全体（:backend:test）
