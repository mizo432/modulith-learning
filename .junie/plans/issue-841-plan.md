# Issue #841 UC-DIS-006 Product Goalを参照する 実装計画

## 対象

- UC-DIS-006「Product Goalを参照する」（RDRA: AG-01 プロダクトディスカバリー）
- 参照対象は INF-DIS-02 Product Goal。関連画面は SCR-002（プロダクトビジョン・目標）

## 前提

- UC-DIS-004 Product Goalの作成（#839）は develop 未マージのため、origin/develop をベースに origin/modulith-learning-839 をマージしてから着手した

## 調査結果（2026-12-07）

- UC-DIS-006: 説明は「現在のProduct Goalの内容と進捗状況を確認する」。前置条件はログインと Product Goal の存在、代替フロー・関連イベントはなし。制約は「表示権限」のみ（認可は API Gateway／authorization に寄せる規約のため本 Issue では扱わない）
- SCR-002 画面属性一覧: Product Goal・期間・状態を表示する。検索・フィルター領域に「検索キーワード（任意、最大100文字）」「状態フィルター（任意、初期値すべて）」がある
- INF-DIS-02: 1 つの Product Vision に複数の Product Goal が属する（多対1）
- #839 の作成処理には「現在」の Goal を一意に決めるルールがなく、作成時の状態は一律 IN_PROGRESS
- 先例: Product Vision 参照（#838）は ProductVisionQueryController（単体のみ、無ければ EntityNotFoundException → 404）。Persona 参照は一覧＋単体
- #839 の ProductGoalQueryService#findById が作成後の再読込に使われている → これを拡張する

## 判断（coordinator 承認済み）

| # | 論点 | 判断 | 根拠 |
|---|------|------|------|
| 1 | 単体取得 | GET /api/v1/product-goals/{id}。存在しなければ EntityNotFoundException → 404（RFC 9457） | 依頼の指示、#838 の先例 |
| 2 | 一覧 | GET /api/v1/product-goals?productVisionId=&status=。両条件とも任意（未指定は絞り込まない）。並びは startDate 昇順、同日は createdAt 昇順。ページングなし | INF-DIS-02（Vision に複数の Goal）、SCR-002 の状態フィルター（初期値すべて）。Goal の件数は Vision あたり少数の前提 |
| 3 | 「現在」の Goal | 専用エンドポイントは作らず、status=IN_PROGRESS の絞り込みで表す | 作成処理に「現在」を一意に決めるルールがないため |
| 4 | 検索キーワード | 対象外 | UC-DIS-006 の記述にないため |
| 5 | 関連する成功指標（INF-DIS-12） | 対象外 | 成功指標が未実装のため |

## Tidy First

- 既存コードの整理は不要。変更は ProductGoalQueryService へのメソッド追加、ProductGoalRepository への派生クエリ追加、ProductGoalExceptionHandler の assignableTypes への QueryController 追加のみ

## 実装内容

- internal: ProductGoalRepository に派生クエリを追加（findByProductVisionId／findByStatus／findByProductVisionIdAndStatus、いずれも Sort 引数）
- internal/query: ProductGoalQueryService#search(productVisionId, status)（null は条件なし。並びは startDate 昇順→createdAt 昇順）
- internal/presentation: ProductGoalQueryController（GET 一覧・GET 単体）。コマンド系とは分ける（CQRS）
- ProductGoalExceptionHandler の assignableTypes に ProductGoalQueryController を追加
- ID はパス変数で string として受ける（Persona 参照の先例と同じく Long.parseLong）

## テスト（TDD、AssertJ のみ）

- small: ProductGoalQueryServiceTest（条件の組み合わせでリポジトリの呼び分け、並び順の指定）
- small: ProductGoalQueryControllerTest（単体 200・404、一覧の条件の受け渡し）
- medium: ProductGoalQueryMediumTest（単体取得、一覧の並び、Vision・状態での絞り込み）

## 検証

- 対象 small／medium、backend small 全体
