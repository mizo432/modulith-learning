# Issue #776 UC-AD-003 リリースを参照する 実装計画

## 対象

- UC-AD-003「リリースを参照する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-01）
- 説明: リリース計画・進捗・結果を確認する
- 関連アクター: ACT-01 従業員（システムの基本利用者）・ACT-02 PO・ACT-04 開発者・ACT-05 トラッキング担当
- 前置条件: ログイン済みであること、リリース計画（INF-AD-01）が存在すること
- 基本フロー: 1. リリース計画画面（SCR-022）にアクセスする → 2. リリース計画の一覧を表示する → 3. リリース計画を選択する → 4. リリース計画の詳細を表示する → 5. 内容を確認する
- 代替フロー・関連イベント: なし
- 制約1: 表示権限 — ログインユーザーは参照権限を持つこと

## 前提

- 仕様: `spec776-task.md`
- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-003 リリースを参照する.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-01 リリース計画_情報属性一覧.md`
- #774（計画）・#775（更新）の決定を引き継ぐ（`docs/plans/issue-774-plan.md`、`docs/plans/issue-775-plan.md`）

## 既存のクエリ側との差分

| 基本フロー | 既存 | 今回 |
|------------|------|------|
| 2. 一覧を表示する | なし（ID を指定した取得だけ） | `GET /api/v1/release-plans` を追加する |
| 3・4. 選択して詳細を表示する | `GET /api/v1/release-plans/{releasePlanId}`（存在しなければ 404、数値でない ID は 400。どちらも RFC 9457） | 変更しない（spec「既存クエリで充足する部分は重複実装しない」） |

## Tidy First（振る舞いを変えない整理）

1. T1: `ReleasePlanQueryController` のクラス Javadoc を、UC-AD-001 の照会と UC-AD-003 の参照の両方を表す文言にした
2. T2: 詳細取得の `orElseThrow` のラムダを private static の `requireReleasePlan` に取り出した。例外の型とメッセージ（`Release plan not found: ` + ID）は変えていない
3. T3: `ReleasePlanExceptionHandler#handleEntityNotFound` に Javadoc（存在しない計画の更新・参照は 404）を付けた

テストを先に書いたため（一覧のテストが未実装のメソッドを参照し、テストのコンパイルが失敗する Red の状態）、整理の直後は本体のコンパイル（`:backend:compileJava`）だけを確かめた。整理で変えた詳細取得の振る舞い（200・404・400）は、実装後に既存の `ReleasePlanQueryControllerTest` と `ViewReleaseMediumTest` で確かめた。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| V1 | 画面 | UC 本文の「リリース計画画面」を正とする。画面は今回作らない | UC複合図では SCR-022 が「Sprint Retrospective」になっており UC と食い違う。画面仕様は正本ではない |
| V2 | 「結果」の表示 | 保存済みの項目と状態（進捗）を返す。実際のリリース日付などは返さない | INF-AD-01 の任意属性（実際のリリース日付・対象Epic・対象Story数）は #774 D10 で列を作っていない。値を設定する UC も未実装 |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `GET /api/v1/release-plans`。全件を `ReleasePlanResponse` の配列で返す。0 件なら 200 と `[]` | 基本フロー2ではプロダクトを選ぶ手順がない。既存の詳細 GET と同じコレクションのパス |
| 絞り込み・ページング | 設けない | UC にも spec にも記述がない |
| 並び順 | 作成日時の降順、同じ時刻なら ID の降順 | UC に指定がない。agiloom の一覧の先例（`IssueQueryService`・`HypothesisQueryService`）に合わせ、毎回同じ順にする |
| 参照権限 | プロダクトでの役割で絞り込まない。`ReleasePlanningRoleCheck` は再利用しない | `ReleasePlanningRoleCheck` は PO・開発者だけを許すため、ACT-01（従業員）・ACT-05 が拒否され UC の関連アクターと矛盾する |
| ログイン済み | backend では判定しない | 認証・認可は API Gateway と authorization に寄せる（AGENTS.md） |
| CQRS | 一覧はクエリ専用の `ReleasePlanQueryController` に置く | spec の実装方針 |

## 実装内容

- internal: `ReleasePlanRepository`（`findAllByOrderByCreatedAtDescIdDesc`）、`ReleasePlanQueryService`（`findAll`）、`ReleasePlanQueryController`（一覧の GET、Tidy T1・T2）、`ReleasePlanExceptionHandler`（Tidy T3）
- テスト: `ReleasePlanQueryServiceTest`（small）、`ReleasePlanQueryControllerTest`（small、一覧を追記）、`ViewReleaseMediumTest`（medium）

## 未対応・確認事項

- SCR-022 画面（frontend）は作っていない（V1）
- api-gateway は `/api/v1/**` を通していない（既存のリリース API すべてに共通）
