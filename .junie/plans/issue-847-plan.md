# Issue #847 UC-DIS-012 仮説を参照する 実装計画

## 対象

- UC-DIS-012「仮説を参照する」（RDRA: AG-01 プロダクトディスカバリー）
- 参照対象は INF-DIS-05 仮説。関連情報 INF-DIS-13 仮説と課題。関連画面は SCR-002（プロダクトビジョン・目標）

## 前提

- UC-DIS-010 仮説の作成（#845）は develop 未マージのため、origin/develop をベースに origin/modulith-learning-845 をマージしてから着手した

## 調査結果（2026-12-08）

- UC-DIS-012: 説明は「登録された仮説の一覧・詳細を確認する」。基本フローは一覧表示→選択→詳細表示。代替フロー・関連イベントはなし。制約は「表示権限」のみ
- SCR-002: 仮説は「関連する仮説一覧」（リンク項目）として表示される。検索・フィルター領域に「検索キーワード（任意）」「状態フィルター（任意、初期値すべて）」がある
- Hypothesis は Product Goal への参照を持たず、関連は INF-DIS-13 仮説と課題のみ（#845 判断 #4 で issue_id 必須の多対1）
- #845 で HypothesisQueryService#findById（作成後の再読込用）が用意済み → これを拡張する
- 先例: #841 ProductGoalQueryController（一覧＋単体、フィルタ任意、404 は RFC 9457）、#844 課題参照（新着順）

## 判断（coordinator 承認済み 2026-12-08）

| # | 論点 | 判断 | 根拠 |
|---|------|------|------|
| 1 | 単体取得 | GET /api/v1/hypotheses/{id}。存在しなければ EntityNotFoundException → 404（RFC 9457）。数値でない ID は 400 | 依頼の指示、#841／#844 の先例 |
| 2 | 一覧のフィルタ | GET /api/v1/hypotheses?issueId=&status=。両方任意（未指定は絞り込まない） | SCR-002 の「関連する仮説一覧」は、Hypothesis が持つ唯一の関連（INF-DIS-13 仮説と課題）で表す。状態は SCR-002 の状態フィルター（初期値すべて）に倣う |
| 3 | 並び順 | createdAt 降順（新着順）、同時刻は id 降順。ページングなし | #844 と同じ。仮説には開始日がない |
| 4 | キーワード検索・ページング | 対象外 | UC-DIS-012 の記述にないため |
| 5 | 表示権限（制約1） | 本 Issue では扱わない | 認証・認可は API Gateway／authorization に寄せる規約 |

## Tidy First

- 既存コードの整理は不要。変更は HypothesisQueryService へのメソッド追加、HypothesisRepository への派生クエリ追加、HypothesisExceptionHandler の assignableTypes への QueryController 追加のみ

## 実装内容

- internal: HypothesisRepository に派生クエリを追加（findByIssueId／findByStatus／findByIssueIdAndStatus、いずれも Sort 引数）
- internal/query: HypothesisQueryService#search(issueId, status)（null は条件なし。並びは createdAt 降順→id 降順）
- internal/presentation: HypothesisQueryController（GET 一覧・GET 単体）。コマンド系とは分ける（CQRS）
- HypothesisExceptionHandler の assignableTypes に HypothesisQueryController を追加
- ID（パス変数・issueId）は string として受け、Long.parseLong で変換（非数値は NumberFormatException＝IllegalArgumentException → 400）

## テスト（TDD、AssertJ のみ）

- small: HypothesisQueryServiceTest（条件の組み合わせでリポジトリの呼び分け、並び順の指定）
- small: HypothesisQueryControllerTest（単体 200・404・非数値 400、一覧の条件の受け渡し、未定義状態 400）
- medium: HypothesisQueryMediumTest（単体取得、一覧の並び、課題・状態での絞り込み）

## 検証

- 対象 small／medium、backend small 全体
