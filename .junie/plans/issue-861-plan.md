# Issue #861 UC-DIS-026 実験結果を記録する 実装計画

## 対象

- UC-DIS-026「実験結果を記録する」（RDRA: AG-01 プロダクトディスカバリー、BUC-DIS-03、ACT-02、優先度 低）
- 更新対象は INF-DIS-11 実験計画（項目辞書 2.6 experiment_plan）。記録後に EVT-DIS-020「実験結果が記録された」を発行する
- 前置条件「実験計画（INF-DIS-11）が既に存在すること」に従い、対象の実験計画が無ければ 404 とする
- 基点は origin/develop（#860 実験計画作成はマージ済み）。#846 の決定「検証結果・学びは仮説ではなく実験計画の属性とする」を前提にする

## 調査結果（2026-12-10）

- #860 で `spi/ExperimentPlan`（result／learning 列あり、作成時は null）、`ExperimentPlanStatus`（DRAFT／IN_PROGRESS／COMPLETED）、
  `ExperimentPlanCommandController`（POST）、`ExperimentPlanExceptionHandler`（400／404／409、RFC 9457）が実装済み。DB 列は追加不要
- 更新の先例は #846 仮説更新（`Hypothesis#update` がエンティティ内で状態遷移を検証し、違反は IllegalStateException → 409）
- RDRA 資料間の食い違い:
  - 学びの桁数: UC 制約 2 は「学びは2000文字以内」、EVT-DIS-020 属性一覧は学び 1000 文字、項目辞書 2.6・物理 DDL は TEXT（無制限）
  - 結果の桁数: EVT-DIS-020 属性一覧は 2000 文字、項目辞書 2.6 は TEXT（無制限）
  - 結果の必須性: UC 制約 1 は「実施結果は必須」、項目辞書 2.6・INF-DIS-11 は任意（COMPLETED 時の必須化は要確認、項目辞書 3 章 #3・4 章 #8）
  - 状態遷移: ビジネスルール.md は 下書き→実施中→完了、INF-DIS-11 は 計画済み→実行中→完了 で、実行中・完了への遷移のトリガーをいずれも UC-DIS-026 としている。実施中へ遷移させる独立した UC は存在しない
  - EVT-DIS-020 は「結論（支持／棄却／不確定）」「記録者」を持つが、物理データモデルに列が無い

## 設計判断（RDRA 矛盾の解決。依頼の優先順位に従う）

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | 実施結果（result）は必須。null・空・空白のみは 400 | 必須性は UC 制約 1 が明示（優先順位 3）。項目辞書の「COMPLETED 時の必須化は要確認」も、#4 で記録時に COMPLETED とするため「COMPLETED のとき結果は必須」として解決する |
| 2 | 実施結果の長さ上限は設けない（TEXT） | 桁数は項目辞書 2.6 の TEXT 無制限（優先順位 1）。EVT-DIS-020 の 2000 文字は採らない（優先順位 4） |
| 3 | 学び（learning）は任意・長さ上限なし（TEXT）。空・空白のみは null に正規化する | 必須でないことは UC（必須は実施結果のみ）と項目辞書で一致。桁数は項目辞書の TEXT 無制限（優先順位 1）を採り、UC 制約 2「2000文字以内」と EVT の 1000 文字は採らない。#860 で UC 制約 2「方法は2000文字以内」を項目辞書優先で不採用とした判断と揃える |
| 4 | 結果を記録すると状態を COMPLETED にする。記録できるのは DRAFT／IN_PROGRESS の実験計画で、COMPLETED の実験計画への再記録は状態遷移違反（IllegalStateException → 409） | 状態の値集合は項目辞書・ビジネスルール（DRAFT／IN_PROGRESS／COMPLETED）。INF-DIS-11 は実行中・完了への遷移をどちらも UC-DIS-026 に割り当てており、実施中へ遷移させる UC は他に無い。DRAFT から記録できなければ UC が実行不能になるため、記録操作で「実施中を経て完了」まで一度に進めるものと解釈する。完了は終端状態（仮説の SUPPORTED／REFUTED と同じ扱い） |
| 5 | 実験名・計画内容・関連仮説・作成日時は変更しない。updated_at のみ更新する | UC の入力項目は実施結果と学びのみ |
| 6 | 結論（支持／棄却／不確定）・記録者は持たない | 物理データモデルに列が無い（優先順位 2）。EVT の属性は根拠にしない（優先順位 4）。仮説の支持／反証は UC-DIS-011 仮説更新で扱う |
| 7 | イベント ExperimentResultRecorded(experimentPlanId, hypothesisId, result, learning, occurredAt) | #1〜#6 と整合させる。関連仮説は EVT-DIS-020 で任意属性として挙がっており、購読側が仮説と結び付けられるよう含める |
| 8 | API は PUT /api/v1/experiment-plans/{experimentPlanId}/result（body: result, learning）→ 200 + ExperimentPlanResponse | 既存の更新 API（PUT /api/v1/hypotheses/{id}）に倣い、記録対象をサブリソース result で表す。パス変数は文字列で受けて SnowflakeId に変換する（既存パターン）。数値でない ID は NumberFormatException（IllegalArgumentException）→ 400 |

- @Version は付けない（productDiscovery の先例）
- 長さ上限の定数は追加しない（#2・#3 により上限なし）
- フロントエンドは対象外

## Tidy First

- `CreateExperimentPlanCommandService` は計画内容（長さ上限なしの必須テキスト）の検証をインラインで書いている。実施結果でも同じ検証が要るため、
  `CommandPreconditions#checkRequiredText(value, fieldName)`（長さ上限なし版）を抽出し、計画内容の検証をそれに置き換える（refactor: コミット、振る舞い不変）

## 実装内容

- spi:
  - `ExperimentPlanStatus#isTerminal()`（COMPLETED のとき true）
  - `ExperimentPlan#recordResult(result, learning, updatedAt)`（終端なら IllegalStateException、それ以外は result／learning を設定し COMPLETED に遷移）
  - `ExperimentResultRecorded` イベント
- internal/command: `RecordExperimentResultCommand`、`RecordExperimentResultCommandService`（入力検証 → findById（無ければ EntityNotFoundException）→ recordResult → save → イベント発行）
- internal/presentation: `RecordExperimentResultRequest`（result は @NotBlank）、`ExperimentPlanCommandController` に PUT `/{experimentPlanId}/result` を追加
- Flyway: 変更なし（result／learning 列は #860 で作成済み）

## テスト（TDD、AssertJ のみ）

- small: `RecordExperimentResultCommandServiceTest`（結果と学びの保存・状態 COMPLETED・updatedAt 更新・作成日時等は不変・IN_PROGRESS からも記録可・イベント発行・学び未入力は null・結果必須（null／空／空白）・実験計画 ID 必須・実験計画不存在 404 相当・COMPLETED への再記録は IllegalStateException・長い結果／学びを受け付ける）
- small: `ExperimentPlanStatusTest`（isTerminal）
- medium: `RecordExperimentResultMediumTest`（保存と参照、イベント発行、再記録の拒否、不存在）
- medium: `ExperimentPlanCommandEndpointMediumTest` に追加（PUT 200・結果未入力 400・不存在 404・再記録 409、エラーは application/problem+json）

## 検証

- 対象 small／medium、backend small 全体（`:backend:test`）
