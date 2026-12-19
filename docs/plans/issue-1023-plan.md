# Issue #1023 UC-PR-008 優先順位を計算する 実装計画

## 対象

- UC-PR-008「優先順位を計算する」（RDRA: AG-03 優先順位決定、BUC-PR-03）
- 関連アクター: ACT-02（プロダクトオーナー）
- 前置条件: ログインしていること、評価基準が定義されていること、要求項目の評価が完了していること
- 基本フロー: 2. 「優先順位を計算」を押す → 3. 評価基準に基づいて優先順位スコアを計算する → 4. 計算結果を表示する → 5. 完了メッセージ
- 代替フロー 3a: 評価が未完了の項目があれば「評価が未完了の項目があります」と未評価項目の一覧を表示する
- 後置条件: 優先順位スコア（INF-PR-02）が更新され、EVT-PR-007「優先順位が計算された」が発行される
- 制約1: 評価基準の重み付けに基づいて計算する

## 前提

- 仕様: `spec1023-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-03 優先順位決定/03.システム境界/01.ユースケース/UC-PR-008 優先順位を計算する.md`（M1）
- INF-PR-02 優先順位スコア（#7 優先順位 Integer 必須、#8 計算日時 DateTime 必須。状態遷移は 評価中 → 評価済み（UC-PR-006）→ 未決定（UC-PR-008）→ 決定済み（UC-PR-009））
- BR-PR-02「優先度スコアは0〜100の範囲で計算」（`04.システム/01.情報/ビジネスルール.md`）
- EVT-PR-007 優先順位が計算された（スコアID・要求項目ID・優先順位・計算者・計算日時。正本ではない）
- #1019〜#1022 の計画（`docs/plans/issue-1019-plan.md`〜`docs/plans/issue-1022-plan.md`）の、チーム単位の権限の判定、RFC 9457、メッセージID付きの WARN、同時の保存の 409 への変換、日時のマイクロ秒への切り捨て（#1287）を引き継ぐ
- 項目辞書（`2_RDRASpec/項目辞書.md`）と物理データモデル（`2_RDRASpec/物理データモデル.md`）に、優先順位スコア・優先順位の定義はない

## RDRA の矛盾の解決

| # | 矛盾 | 解決 | 根拠 |
|---|------|------|------|
| M1 | spec が UC 定義として示す `UC-PR-008 Kano評価結果を参照する.md` の内容は別の UC である | 正本は同じフォルダの `UC-PR-008 優先順位を計算する.md`。Kano 評価結果の参照は対象外 | Issue の題名、ACT-02、優先度「高」、BUC-PR-03 が一致する |
| M2 | INF-PR-02 は Kano カテゴリ・リスクレベル・コスト見積りも属性に持つ | priority_scores に列は足さず、計算のたびに Kano 分類結果・リスク評価結果・コスト見積りの各テーブルを照会する | #1020〜#1022 と同じ扱い（各結果は独自の ID を持つ別の情報） |
| M3 | 計算の単位（どの要求項目を計算するか）が UC に書かれていない | スクラムチーム単位で、チームの DONE 以外の要求項目を対象にする | 要求項目はチームに属し、PO の権限もチーム単位。完了した項目を含めると、評価のない完了済みの項目のために 3a から抜け出せなくなる |
| M4 | 「評価が完了した」の定義がない | 価値スコア・Kano 分類結果・リスク評価結果・コスト見積りの 4 つがそろっていること | 評価基準は 4 カテゴリ（VALUE・KANO・RISK・COST）が必須で（`EvaluationCriteria.validateRequiredCategories`）、計算に 4 つすべてが要る |
| M5 | 「評価済み」の状態が実装されていない（評価中のまま） | 状態のコード値に UNDECIDED（未決定）を加え、計算すると EVALUATING または UNDECIDED から UNDECIDED にする。再計算も許す（200） | 未決定は終端状態ではない（遷移先に決定済みがある）ため、spec の「終端状態の更新は 409」は当てはまらない。評価済みは計算の前提（M4）で表す |
| M6 | EVT-PR-007 の要求項目IDのフィールド名 | `backlogItemId` にする | #1019〜#1022 と同じ。EVT は正本ではない |
| M7 | 優先順位スコアと優先順位の区別がない | 計算スコア（0〜100、小数 2 桁）と優先順位（1 からの整数）を別の列にする | INF-PR-02 #7 は Integer、BR-PR-02 は範囲を持つスコア |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | `POST /api/v1/scrum-teams/{scrumTeamId}/priority-calculations`。本文は `{"actorEmployeeId":"…"}`、成功は 200 | 計算は冪等でない操作の実行のため POST。操作者を本文で受ける既存の方式（`EstimateCostRequest`）に合わせる |
| D2 | 判定の順は 400 → 404（チーム）→ 403 → 404（評価基準）→ 409（3a）→ 計算 → 409（同時の保存） | 役割の判定にチームが要る。評価基準は前置条件のため 3a より先に確かめる |
| D3 | 新しいポート `PriorityDecisionScrumTeamQuery.findProductId(scrumTeamId)` を productDiscovery 側で実装する。プロダクトが論理削除済みでも ID を返し、403 は役割の判定で出す | 評価基準はプロダクト単位のため、チームからプロダクトを引く。`isProductOwnerOfTeam` は削除済みのとき false を返す |
| D4 | ポート `PriorityDecisionBacklogItemQuery.findBacklogItemIdsToPrioritize(scrumTeamId)` を加え、DONE 以外の要求項目の ID を昇順で返す | M3。順序を決めて 3a の一覧を安定させる |
| D5 | スコア ＝ Σ（カテゴリの重みの合計 × 0〜1 に正規化した値）を BigDecimal（`MathContext.DECIMAL64`）で計算し、最後に小数 2 桁へ HALF_UP で丸める。正規化は、価値 (v−1)/9、Kano は MUST_BE 1・ONE_DIMENSIONAL 0.75・ATTRACTIVE 0.5・INDIFFERENT 0.25・REVERSE 0、リスクは LOW 1・MEDIUM 0.5・HIGH 0、コストは「同じ単位の中での実装コストの最小値 ÷ 自分の実装コスト」 | RDRA に換算方法がない。重みの合計は 100（INF-PR-01）のため、各値を 0〜1 にすれば 0〜100 に収まる（BR-PR-02）。区分値の分岐は enum 定数で行う（ADR-003） |
| D6 | 優先順位はスコアの降順に 1 から付け、同点は同じ順位にする（1, 2, 2, 4） | 決まった規則で順位を付けるため |
| D7 | priority_scores に `calculated_score NUMERIC(5,2)`、`priority INTEGER`、`calculated_by BIGINT`、`calculated_at TIMESTAMP` を NULL 可で加える。4 列すべて NULL か、すべて値ありかを CHECK する。status の CHECK を EVALUATING・UNDECIDED に作り直す。FK は張らない | 計算前の行が残るため NULL を許す。計算者は他モジュールの従業員 |
| D8 | 3a は `UnevaluatedBacklogItemsException` で 409（`w.ag.pr.2010`）にし、拡張プロパティ `unevaluatedItems`（`[{backlogItemId, missingCategories}]`）を付ける | 未評価項目の一覧を返す（3a）。`IllegalStateException` はすでに 2003 に割り当てられている |
| D9 | 保存時の version の競合は `PriorityCalculationConflictException` で 409（`w.ag.pr.2011`）にする。ORM のメッセージは応答とログに含めない | 既存の 409（2003、2005〜2009）と区別する。#1019〜#1022 と同じ方式 |
| D10 | 計算を Spring に依存しない `PriorityCalculator` に分ける | small テストで計算式を直接確かめるため |
| D11 | `PriorityScore.calculate(score, priority, calculatedBy, calculatedAt)` は値を検証してから書き換え、計算日時と更新日時をマイクロ秒に切り捨てる | spec 注意事項（#1287）。範囲外で一部だけ書き換えない |
| D12 | 既存の `evaluate`・`reevaluate` でも評価日時をマイクロ秒に切り捨てる | spec 注意事項（#1287）。#1020〜#1022 の集約と同じ |
| D13 | イベントは `saveAllAndFlush` の戻り値（保存した後のエンティティ）から作る | #1019〜#1022 と同じ |
| D14 | 計算対象がないときは 200 で空の一覧を返し、イベントは出さない | 対象 0 件は前置条件違反ではない |
| D15 | 応答は `{scrumTeamId, evaluationCriteriaId, calculatedBy, calculatedAt, priorityScores:[{id, backlogItemId, calculatedScore, priority, status}]}`。ID は文字列 | 基本フロー4「計算結果を表示する」 |
| D16 | 評価し直したときに計算結果を無効にすることはしない | 要求ソースにない |

## API

- `POST /api/v1/scrum-teams/{scrumTeamId}/priority-calculations`
- 200: 計算結果（D15）
- 400（`w.ag.pr.2001`）: 数値でない ID、操作者の省略・null・空白、読めない本文
- 403（`w.ag.pr.2002`）: 操作者がチームの PO でない（SM、開発者、チーム外、別チームの PO、チームのプロダクトが論理削除済みの場合を含む）。detail は「Only the product owner of the team can calculate priority: team {id}」
- 404（`w.ag.pr.2004`）: チームが存在しない（「Scrum team not found: {id}」）、プロダクトに評価基準がない（「Evaluation criteria not found: product {id}」）
- 409（`w.ag.pr.2010`）: 評価が未完了の要求項目がある（3a）。`unevaluatedItems` に要求項目ID（文字列）と欠けているカテゴリ（コード値、定義順）
- 409（`w.ag.pr.2011`）: 同時の更新と競合した
- エラー応答は RFC 9457（application/problem+json）

## 永続化

- `backend/src/main/resources/db/migration/ag/V20261228100000__add_priority_calculation_to_priority_scores.sql`（V20261227100000 の次。どの領域のフォルダにも同じ番号がないことを確かめた）
- エンティティ `PriorityScore`（spi）に 4 つの列と `calculate` を加え、リポジトリ 4 つに `findByBacklogItemIdIn` を加えた（要求項目ごとに照会しない）
- テストのプロファイルは Hibernate の create-drop でスキーマを作るため、スクリプトの内容は `PriorityCalculationMigrationTest` で検証した。あわせて、postgres:17 のコンテナに ag のスクリプト（V20261223〜V20261228）を順に `ON_ERROR_STOP` で流し、このスクリプトが適用できること（作成時の名前のない CHECK に PostgreSQL が付けた名前が `priority_scores_status_check` であること）を確かめた。計算前の行（4 列とも NULL・EVALUATING）、計算スコア 0.00 と 100.00・優先順位 1 の UNDECIDED の行、EVALUATING から UNDECIDED への計算結果の更新を受け付け、計算スコア 100.01・-0.01、優先順位 0、4 列のうち一部だけの値、未知の状態（DECIDED）を拒否することを確かめた

## Tidy First（振る舞いを変えない整理）

1. T1: `PriorityDecisionPermissions.requireProductOwnerOfBacklogItemTeam` から、チームの PO であることを確かめる部分を `requireProductOwnerOfTeam(roleCheck, scrumTeamId, actorEmployeeId, operation)` として取り出した。拒否のメッセージ（「Only the product owner of the team can …: team N」）は変えていない
2. T2: `PriorityDecisionExceptionHandler` の、UC を加えるたびに古くなる Javadoc の対象の列挙（`NOT_FOUND` の定数、`handleEntityNotFound`）を、文言の所有者 `NotFoundExceptions` を参照する書き方に直した
3. T3: `PriorityDecisionBacklogItemQuery` のクラスの Javadoc の「評価・分類する要求項目」と、その実装の Javadoc を、どの操作が使うかを各メソッドに書く書き方に直した

整理のたびに `./gradlew :backend:compileJava` が通ることを確かめた。

## TDD

- テストは前回の run（write_tests の途中で中断）で作成済みのものを土台にした。`./gradlew :backend:compileTestJava` が未実装の型・メソッド・定数の不足だけで失敗すること（Red、166 件。「シンボルを見つけられません」165 件と、未実装のゲッターへのメソッド参照 1 件）を確かめた
- 実装後（Green）の確認結果は「確認結果」の節に記録する

- 誤実装を入れて、識別テストが意図した理由で失敗することを確かめた（作業ツリーの使い捨てのコピーで 1 つずつ入れ、対象のテストクラスを `./gradlew :backend:test --tests <クラス> --rerun` で実行した後にコピーを削除した）
  - 丸めを HALF_EVEN にする: `PriorityCalculatorTest.shouldRoundHalfUp` が失敗した
  - 同点の後の順位を飛ばさない: `PriorityCalculatorTest.shouldRankByScoreDescendingWithTies` が失敗した
  - 同じカテゴリの最初の評価項目の重みだけを使う: `PriorityCalculatorTest.shouldSumWeightsInSameCategory` が失敗した
  - コストの最小値を単位をまたいで求める: `PriorityCalculatorTest` の 3 件が失敗した
  - `calculate` の切り捨てを外す: `PriorityScoreTest.shouldTruncateCalculatedAt` が失敗した
  - `reevaluate` の切り捨てを外す: `PriorityScoreTest.shouldTruncateEvaluatedAtOnReevaluate` が失敗した
  - `calculate` で検証の前に状態を書き換える: `PriorityScoreTest` の 2 件が失敗した
  - 保存する前の一覧からイベントを作る: `CalculatePriorityCommandServiceTest.shouldPublishFromSavedEntities` が失敗した
  - 3a の判定を外す（評価がそろった項目だけ保存する）: `CalculatePriorityCommandServiceTest` の 3 件が失敗した
  - PO または開発者で判定する: `CalculatePriorityCommandServiceTest` の 18 件が失敗した
  - version の競合を変換しない: `CalculatePriorityCommandServiceTest.shouldConvertOptimisticLockFailure` が失敗した
  - 計算対象に DONE を含める: `PriorityDecisionBacklogItemQueryImplTest` の 2 件が失敗した
  - 計算対象を ID の昇順に並べない: `PriorityDecisionBacklogItemQueryImplTest.shouldReturnNotDoneItemIdsInIdOrder` が失敗した
  - 例外ハンドラの `assignableTypes` からコントローラを外す: `PriorityCalculationCommandControllerTest` の 8 件が失敗した
  - 3a の応答から `unevaluatedItems` を外す: `PriorityCalculationCommandControllerTest.shouldReturn409WithUnevaluatedItems` が失敗した
  - 同時の更新の競合を 2009 で記録する: `PriorityCalculationCommandControllerTest.shouldReturn409OnConcurrentCalculation` が失敗した

## 確認結果

- `./gradlew :backend:compileJava :backend:compileTestJava`: 成功（NullAway のエラーなし）
- `./gradlew :backend:test --tests 'undecided.agiloom.priorityDecision.*' --tests '*PriorityDecisionBacklogItemQueryImplTest' --tests '*PriorityDecisionScrumTeamQueryImplTest' --tests '*PriorityDecisionRoleCheckImplTest'`: 518 件、失敗 0（CalculatePriorityCommandServiceTest 19・PriorityCalculationCommandControllerTest 11・PriorityCalculatorTest 22・PriorityCalculationMigrationTest 6・PriorityScoreTest 23・PriorityScoreStatusTest 4・PriorityScoreMigrationTest 9・PriorityDecisionBacklogItemQueryImplTest 5・PriorityDecisionScrumTeamQueryImplTest 3 を含む）
- `./gradlew :backend:mediumTest --tests 'undecided.agiloom.priorityDecision.*'`: CalculatePriority 12・EstimateCost 17・EvaluateRisk 16・ClassifyKanoCategory 16・EvaluateValue 11・DefineEvaluationCriteria 17・UpdateEvaluationCriteria 15・ViewEvaluationCriteria 8 件（計 112 件）、失敗 0
- `./gradlew :backend:sensorTest --rerun`（ArchitectureTest・ModulithTest）: 17 件、失敗 0、スキップ 1（既存の `@Disabled`）
- `./gradlew :backend:test --rerun`: 6275 件、失敗 0、スキップ 1

## スコープ外

- `UC-PR-008 Kano評価結果を参照する.md` の機能（M1）
- 優先順位の決定（UC-PR-009）と、決定済み・再検討中の状態
- 状態「評価済み」を持つこと（M5）
- 評価し直したときに計算結果を無効にすること（D16）
- EVT-PR-007 の受信側と、優先順位の参照 API
- SCR-010 の画面と api-gateway のルーティング（既存の priorityDecision の API にもない）
- VAR-PR-01（計算タイプ）の切り替え（UC-PR-008 の本文と制約にない）
