# Issue #844 UC-DIS-009 課題を参照する 実装計画

## 対象

- UC-DIS-009「課題を参照する」（RDRA: AG-01 プロダクトディスカバリー）
- 参照対象は INF-DIS-03 課題。関連画面は SCR-004（フィードバック管理）
- 基本フロー: 課題の一覧を表示 → 対象を選択 → 詳細を表示

## 前提

- UC-DIS-007 課題の登録（#842、PR #1196）は develop にマージ済みのため、origin/develop から直接着手した

## 調査結果（2026-12-08）

- UC-DIS-009: 前置条件はログインと課題の存在。代替フロー・関連イベントはなし。制約は「表示権限」のみ
- SCR-004 フィードバック管理: 検索・フィルター領域は「種類・状態・優先度」。課題一覧領域の表示項目はタイトル・背景・影響・課題状態・報告者
- #842 の判断で Issue は優先度・project_id を持たず、他集約への参照もない
- #842 で IssueQueryService#findById（登録後の再読込用）が用意済み → これを拡張する
- 先例: #841 ProductGoalQueryController（一覧＋単体、フィルタ任意、404 は RFC 9457）

## 判断（coordinator 承認済み 2026-12-08）

| # | 論点 | 判断 | 根拠 |
|---|------|------|------|
| 1 | 単体取得 | GET /api/v1/issues/{id}。存在しなければ EntityNotFoundException → 404（RFC 9457）。数値でない ID は 400 | 依頼の指示、#841 の先例 |
| 2 | 一覧のフィルタ | GET /api/v1/issues?status=。状態のみ・任意（未指定は全件） | SCR-004 のフィルター（種類・状態・優先度）のうち、種類はエンドポイントで固定、優先度は Issue に属性がない（#842 判断 #2） |
| 3 | 並び順 | createdAt 降順（新着順）、同時刻は id 降順。ページングなし | Issue には開始日がなく、課題の収集・整理では新着順が自然。#841 は開始日基準で前提が異なる |
| 4 | キーワード検索・ページング | 対象外 | UC-DIS-009 の記述にないため |
| 5 | 表示権限（制約1） | 本 Issue では扱わない | 認証・認可は API Gateway／authorization に寄せる規約 |

## Tidy First

- 既存コードの整理は不要。変更は IssueQueryService へのメソッド追加、IssueRepository への派生クエリ追加、IssueExceptionHandler の assignableTypes への QueryController 追加のみ

## 実装内容

- internal: IssueRepository に findByStatus(IssueStatus, Sort) を追加
- internal/query: IssueQueryService#search(status)（null は条件なし。並びは createdAt 降順→id 降順）
- internal/presentation: IssueQueryController（GET 一覧・GET 単体）。コマンド系とは分ける（CQRS）
- IssueExceptionHandler の assignableTypes に IssueQueryController を追加。パス変数の型不一致（MethodArgumentTypeMismatchException 等）は Spring 既定の 400

## テスト（TDD、アサーションは AssertJ のみ）

- small: IssueQueryServiceTest（状態の有無でリポジトリの呼び分け、並び順の指定）
- small: IssueQueryControllerTest（MockMvcTester。単体 200・404 Problem Details・数値でない ID 400、一覧の全件・状態での絞り込み）
- medium: IssueQueryMediumTest（単体取得、存在しない ID、一覧の新着順、状態での絞り込み）

## 検証

- 対象 small／medium、backend small 全体（:backend:test）
