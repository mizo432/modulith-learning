# Issue #859 UC-DIS-024 Kano評価結果を参照する 実装計画

## 対象

- UC-DIS-024「Kano評価結果を参照する」（RDRA: AG-01 プロダクトディスカバリー、BUC-DIS-05）
- 参照対象は INF-DIS-10 Kano評価結果（物理テーブル kano_evaluation、実装は undecided_ag.kano_evaluations）。分類基準は INF-DIS-14 Kanoカテゴリ（区分値 KanoClassification）。関連画面は SCR-004（フィードバック管理）

## 調査結果（2026-12-09）

- UC-DIS-024: 説明は「要望のKano分類結果を確認する」。基本フローは一覧表示→選択→Kano分類結果の表示。代替フロー・関連イベントはなし。制約は「表示権限」のみ
- SCR-004: 関連情報領域に「Kano質問票・評価結果の一覧」（要望に属する）、項目「Kano分類（選択、任意、必須／一元的／魅力／無関心／逆転）」がある。「Kano評価は要望種類のみ対象」
- #857 で集約 KanoEvaluation（spi）・KanoEvaluationRepository・KanoEvaluationQueryService#findById（作成後の再読込用）、#858 で評価の実施（回答数・分類の設定）が実装済み。テーブル変更は不要（request_id にインデックスあり）
- 先例: #841 Product Goal 参照、#844 課題参照、#847 仮説参照（QueryController を分離、一覧＋単体、404/400 は RFC 9457）

## 判断

| # | 論点 | 判断 | 根拠 |
|---|------|------|------|
| 1 | 単体取得 | GET /api/v1/kano-evaluations/{id}。存在しなければ EntityNotFoundException → 404（RFC 9457）。数値でない ID は 400 | 依頼の指示、#841／#844／#847 の先例 |
| 2 | 一覧のフィルタ | GET /api/v1/kano-evaluations?requestId=&classification=。両方任意（未指定は絞り込まない） | UC の説明「要望の Kano分類結果」と SCR-004 の関連情報（要望ごとの質問票・評価結果の一覧）から要望ID、SCR-004 の Kano分類（選択）から分類 |
| 3 | 未評価（回答数・分類が未設定）の Kano評価 | 分類を指定しない一覧には含める。分類を指定した場合は該当しない | SCR-004 は質問票と評価結果を一つの一覧で表示する。分類が未設定であることも参照結果の一部 |
| 4 | 並び順 | createdAt 降順（新着順）、同時刻は id 降順。ページングなし | #844／#847 と同じ |
| 5 | キーワード検索・ページング | 対象外 | UC-DIS-024 の記述にないため |
| 6 | 表示権限（制約1） | 本 Issue では扱わない | 認証・認可は API Gateway／authorization に寄せる規約 |
| 7 | レスポンス | 既存の KanoEvaluationResponse（#857）をそのまま使う | 分類・回答数・質問を含み、参照に必要な項目が揃っている |

- RDRA 資料間の不整合: 分類の表示名が SCR-004 画面定義（必須、魅力、一元的、無関心、逆転）と画面属性一覧（当たり前/一元/魅力的/無関心/逆）で揺れているが、API はコード値のみを返し表示名はフロント側で対応付けるため（ADR-003）、本 Issue には影響しない

## Tidy First

- 既存コードの整理は不要。変更は KanoEvaluationQueryService へのメソッド追加、KanoEvaluationRepository への派生クエリ追加、KanoEvaluationExceptionHandler の assignableTypes への QueryController 追加のみ

## 実装内容

- internal: KanoEvaluationRepository に派生クエリを追加（findByRequestId／findByClassification／findByRequestIdAndClassification、いずれも Sort 引数）
- internal/query: KanoEvaluationQueryService#search(requestId, classification)（null は条件なし。並びは createdAt 降順→id 降順）
- internal/presentation: KanoEvaluationQueryController（GET 一覧・GET 単体）。コマンド系とは分ける（CQRS）
- KanoEvaluationExceptionHandler の assignableTypes に KanoEvaluationQueryController を追加
- ID（パス変数・requestId）は string として受け、Long.parseLong で変換（非数値は NumberFormatException＝IllegalArgumentException → 400）

## テスト（TDD、AssertJ のみ）

- small: KanoEvaluationQueryServiceTest（条件の組み合わせでリポジトリの呼び分け、並び順の指定）
- small: KanoEvaluationQueryControllerTest（単体 200・404・非数値 400、一覧の条件の受け渡し、非数値の要望ID 400、未定義の分類 400）
- medium: KanoEvaluationQueryMediumTest（単体取得、一覧の並び、要望・分類での絞り込み、未評価の扱い）

## 検証

- 対象 small／medium、backend small 全体（:backend:test）
