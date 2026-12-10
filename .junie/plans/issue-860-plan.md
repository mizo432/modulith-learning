# Issue #860 UC-DIS-025 実験計画を作成する 実装計画

## 対象

- UC-DIS-025「実験計画を作成する」（RDRA: AG-01 プロダクトディスカバリー、BUC-DIS-03、ACT-02、優先度 低）
- 作成対象は INF-DIS-11 実験計画（項目辞書 2.6 experiment_plan）。作成後に EVT-DIS-019「実験計画が作成された」を発行する
- 前置条件「仮説（INF-DIS-05）が既に存在すること」に従い、関連仮説（#845 の Hypothesis）の存在を確認する
- 基点は origin/develop（#845 仮説作成、#846 仮説更新、#839 Product Goal 作成はマージ済み）

## 調査結果（2026-12-10）

- productDiscovery に実験計画のコードは存在しない（新規集約）。#845 仮説作成を先例とする
- #846 の決定「検証結果・学びは仮説には持たせず、experiment_plan（項目辞書 2.6）の属性とする」を前提にする
- RDRA 資料間の食い違い:
  - 入力項目: UC は「実験名、目的、方法、期間、関連仮説」、物理データモデル・項目辞書 2.6 の列は title／plan_content／result／learning／state と hypothesis_id のみ（目的・方法・期間の列は無い）
  - 必須項目: UC 制約 1 は「実験名、目的は必須」、項目辞書 2.6 の plan_content は任意、INF-DIS-06 では planContent 必須
  - 方法の桁数: UC 制約 2 は「方法は2000文字以内」、EVT-DIS-019 は方法 1000 文字。物理データモデルに方法の列は無く、plan_content は TEXT（項目辞書で無制限）
  - 実験名の桁数: EVT-DIS-019 は 500 文字、項目辞書 2.6・物理 DDL は VARCHAR(200)
  - 目標との関連: UC 説明・INF-DIS-11・EVT-DIS-019 は Product Goal との関連を挙げるが、物理データモデルの experiment_plan には product_goal_id が無い（FK は hypothesis のみ）
  - 状態: INF-DIS-11 は 計画済み／実行中／完了、INF-DIS-06 は状態なし、項目辞書・物理データモデル・ビジネスルールは DRAFT／IN_PROGRESS／COMPLETED（初期値 DRAFT、Issue #562）
  - 作成者: EVT-DIS-019 は必須、物理データモデルに列なし

## 設計判断（RDRA 矛盾の解決。依頼の優先順位に従う）

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | テーブル構造は物理データモデルどおり title／plan_content／result／learning／state と hypothesis_id のみとし、目的・方法・期間の独立列は作らない。目的・方法・期間は「計画内容（planContent）」に記述する | 優先順位 2: テーブル構造は物理データモデルが正 |
| 2 | 実験名（title）は必須・最大 200 文字 | 必須は UC 制約 1、桁数は項目辞書 2.6（優先順位 1）。EVT の 500 文字は採らない（優先順位 4） |
| 3 | 計画内容（planContent）は必須・TEXT（最大長チェックなし）。DB 列も NOT NULL とする | UC 制約 1 が「目的」を必須と明示（優先順位 3）。目的は #1 により計画内容に記述するため、計画内容を必須とする（INF-DIS-06 の planContent 必須とも一致）。桁数は項目辞書の TEXT 無制限（優先順位 1）。kano_evaluations で UC 必須の質問列を NOT NULL にした先例に倣う |
| 4 | UC 制約 2「方法は2000文字以内」は適用しない | 方法の独立列が無く（#1）、計画内容の長さは項目辞書で無制限（優先順位 1）。EVT の 1000 文字も採らない（優先順位 4） |
| 5 | 関連仮説（hypothesisId）は必須の多対1。同一スキーマ内で hypotheses(id) へ FK（ON DELETE RESTRICT）。存在しない仮説 ID は EntityNotFoundException → 404 | 物理データモデル（hypothesis_id NOT NULL＋FK、優先順位 2）、UC 前置条件。404 は #845 の先例 |
| 6 | Product Goal との関連（product_goal_id）は持たない | 物理データモデルに列・FK が無い（優先順位 2）。仮説→課題の経路で辿れる。必要になれば物理データモデルの改訂を起点に別 Issue で扱う |
| 7 | 作成時の状態は DRAFT。状態値は DRAFT／IN_PROGRESS／COMPLETED | 項目辞書 2.6 の初期値（優先順位 1）、物理データモデル・ビジネスルール（Issue #562）。INF-DIS-11 の状態名は採らない |
| 8 | 結果（result）・学び（learning）は列として持つ（任意 TEXT）が、作成 API では受け付けず null で作成する | UC の基本フローの入力項目に無い。記録は UC-DIS-026「実験結果を記録する」が担う。#846 の決定により結果・学びは実験計画側に属する |
| 9 | 作成者は持たない | 物理データモデルに列なし（#845 と同じ） |
| 10 | 期間は持たない | 物理データモデルに列なし（優先順位 2）。#1 により計画内容に記述する |
| 11 | イベント ExperimentPlanCreated(experimentPlanId, hypothesisId, title, planContent, occurredAt) | #1〜#10 と整合させる。EVT-DIS-019 の属性は根拠にしない（優先順位 4） |

- 名前: エンティティ `spi/ExperimentPlan`、状態 `spi/ExperimentPlanStatus`、イベント `spi/ExperimentPlanCreated`。テーブルは先例に倣い複数形 `undecided_ag.experiment_plans`（status 列、version 列なし、created_at／updated_at は TIMESTAMP）
- 長さ制約は ExperimentPlan の定数（TITLE_MAX_LENGTH=200）を単一の情報源とする（ADR-002）
- @Version は付けない（productDiscovery の先例）
- 仮説の状態による作成制限（終端の仮説には作成不可など）は UC・ビジネスルールに無いため設けない
- 状態遷移（DRAFT→IN_PROGRESS→COMPLETED）の振る舞いは UC-DIS-026 の範囲とし、本 Issue では enum の値集合のみ定義する
- 参照系は対象外。コマンドコントローラが作成結果を返すため ExperimentPlanQueryService#findById のみ用意する
- フロントエンドは対象外

## Tidy First

- 既存コードで本 Issue のために整理すべき箇所は無い（入力検証は #845 で抽出済みの CommandPreconditions#checkRequiredText／checkMaxLength をそのまま使える）。refactor コミットは作らない

## 実装内容

- spi: ExperimentPlan、ExperimentPlanStatus、ExperimentPlanCreated
- internal: ExperimentPlanRepository、command/CreateExperimentPlanCommand・CreateExperimentPlanCommandService、query/ExperimentPlanQueryService、presentation/CreateExperimentPlanRequest・ExperimentPlanResponse・ExperimentPlanResponseConverter・ExperimentPlanCommandController・ExperimentPlanExceptionHandler（IAE→400、EntityNotFoundException→404、ISE→409、RFC 9457）
- API: POST /api/v1/experiment-plans → 200 + ExperimentPlanResponse
- Flyway: ag/V20261210100000__add_experiment_plans_table.sql（FK fk_experiment_plans_hypothesis、インデックス idx_experiment_plans_hypothesis_id）

## テスト（TDD、AssertJ のみ）

- small: CreateExperimentPlanCommandServiceTest（全項目保存・状態 DRAFT・結果と学びは null・イベント発行・実験名必須（null／空／空白）・計画内容必須（null／空白）・仮説ID必須・仮説不存在・実験名 200 文字境界）
- medium: ExperimentPlanMediumTest（保存と参照、イベント発行、1仮説に複数作成、仮説不存在）
- medium: ExperimentPlanCommandEndpointMediumTest（POST 200・実験名／計画内容未入力 400・実験名 201 文字 400・仮説未指定 400・仮説不存在 404、エラーは application/problem+json）
- 仮説を deleteAll する既存テストが FK に阻まれないよう、medium テストは作成した実験計画を片付ける

## 検証

- 対象 small／medium、backend small 全体（`:backend:test`）
