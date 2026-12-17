# Issue #1022 UC-PR-007 コストを見積もる 実装計画

## 対象

- UC-PR-007「コストを見積もる」（RDRA: AG-03 優先順位決定、BUC-PR-02）
- 関連アクター: ACT-04（開発者）
- 前置条件: ログインしていること、見積もり対象の要求項目が存在すること
- 基本フロー: 2. 要求項目を選ぶ → 3. 実装コストと維持コストを入力する → 4. 保存する → 5. コスト見積り（INF-PR-05）を登録する → 6. 完了メッセージ
- 代替フロー 3a: コストが未入力ならエラー
- 後置条件: INF-PR-05 が登録され、EVT-PR-006「コストが見積もられた」が発行される（基本フロー5 の完了後）
- 制約1: コストは人日またはストーリーポイントで入力する

## 前提

- 仕様: `spec1022-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-03 優先順位決定/03.システム境界/01.ユースケース/UC-PR-007 コストを見積もる.md`（M1）
- BUC-PR-02（アクティビティ4「コスト評価」の担当は ACT-04、アクティビティ6「評価結果の更新」、制約2「評価者・日時を記録する」）
- INF-PR-05 コスト見積り（コストID・要求項目ID・実装コスト Integer（必須）・維持コスト Integer（任意）・見積もり者・見積もり日時（必須）・更新日時・備考（任意）。単一性「1つのコスト見積りは1つの要求項目の実装・維持コスト」。状態遷移は 未見積もり → 見積もり済み、見積もり済み → 見積もり済み）
- EVT-PR-006 コストが見積もられた（ペイロード costId・requirementId・implementationCost・maintenanceCost（任意）・estimatedBy・estimatedAt、制約「1以上」、権限要件「開発者」。正本ではない）
- SCR-010（コスト見積りは Integer・必須・1以上。正本ではない）
- #1019〜#1021 の計画（`docs/plans/issue-1019-plan.md`〜`docs/plans/issue-1021-plan.md`）の、チーム単位の権限の判定、判定の順（404 → 403）、RFC 9457、メッセージID付きの WARN、同時の保存の 409 への変換、見積もり直しでも発行する方針、日時のマイクロ秒への切り捨て（#1287）を引き継ぐ
- 項目辞書（`2_RDRASpec/項目辞書.md`）と物理データモデル（`2_RDRASpec/物理データモデル.md`）に、コスト・見積りの定義はない

## RDRA の矛盾の解決

| # | 矛盾 | 解決 | 根拠 |
|---|------|------|------|
| M1 | spec が UC 定義として示す `UC-PR-007 Kano評価を実施する.md` の内容は Kano 評価（ACT-01・ACT-02、SCR-012、INF-PR-02〜04、EVT-PR-005）である | 正本は同じフォルダの `UC-PR-007 コストを見積もる.md`。Kano 評価は対象外 | Issue の題名、spec の ACT-04 と優先度「高」に一致する。#1021 M1 と同じ扱い |
| M2 | BUC-PR-02 のアクター表では ACT-02 の役割欄に「価値、リスク、コストを評価する」とあるが、UC の関連アクター・BUC のアクティビティ4・EVT の権限要件は開発者だけ | 開発者（ACT-04）だけに許し、PO と SM は 403 にする | UC の関連アクター（spec の冒頭も ACT-04）。アクティビティ表と EVT の権限要件も一致する |
| M3 | 代替フロー3a の「コスト」が実装コストと維持コストのどちらを指すか定まらない | 実装コストは必須。維持コストは任意にし、値があるときだけ検証する | UC は維持コストを必須と明示していない。INF と EVT はどちらも実装コストだけを必須にしている。#1021 M3 と同じ扱い |
| M4 | 項目辞書に範囲と型の定義がない | 1 以上の整数。上限は Integer の上限（`Integer.MAX_VALUE`）。DB は INTEGER と CHECK (>= 1)。API は小数を丸めずに拒否する | INF の型 Integer。EVT と SCR-010 の「1以上」は補助の証拠。業務上の上限はソースにないため作らない |
| M5 | 制約1 の単位（人日／ストーリーポイント）を INF が持たない | 区分値 `CostUnit`（PERSON_DAY「人日」・STORY_POINT「ストーリーポイント」）を必須で受け取って保存する。単位は 1 つの見積りで実装コストと維持コストに共通 | 単位がないと整数の意味が定まらず、制約1 を検証できない（BUC 制約1「評価の再現性」）。ADR-003 |
| M6 | INF に状態遷移（未見積もり → 見積もり済み → 見積もり済み）がある | 状態の列は持たない。行がなければ未見積もり、あれば見積もり済み。見積もり済み → 見積もり済みの遷移があるので終端状態ではなく、見積もり直し（200）を許す。spec の「終端状態の更新は 409」は当てはまらない | 項目辞書に初期ステータスの定義がない。INF の遷移表 |
| M7 | INF に備考と更新日時がある | 備考は受け取らず、列も作らない。更新日時は updated_at として持つ | UC の入力に備考がない（#1021 M2 と同じ扱い） |
| M8 | EVT-PR-006 のフィールド名が requirementId | `backlogItemId` にする | #1019〜#1021 と同じ。EVT は正本ではない |
| M9 | `PriorityScore` の Javadoc に「コストは UC-PR-007〜008 で加える」とあった | 別のテーブル `cost_estimates` に持ち、priority_scores は変えない | INF-PR-05 は独自の ID を持つ別の情報。priority_scores.value_score は NOT NULL のため、列を加えると価値の評価の前に見積もれなくなる（#1021 M10 と同じ） |
| M10 | 1 つの要求項目にいくつ見積りを持つか | 要求項目ごとに 1 つ（一意制約）。見積もり直すと同じ行を更新する | INF の単一性、BUC アクティビティ6 |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | spi に集約 `CostEstimate`、区分値 `CostUnit`、イベント `CostEstimated` を置く | INF-PR-05、ADR-003、#1021 と同じ構成 |
| D2 | `PUT /api/v1/backlog-items/{backlogItemId}/cost-estimate`。本文は `{"actorEmployeeId":"…","implementationCost":5,"maintenanceCost":3,"costUnit":"STORY_POINT"}`（maintenanceCost は任意）。初めての見積もり・見積もり直しとも 200 | 要求項目に 1 つの見積りを冪等に設定する（M10）。#1019〜#1021 と同じ方式 |
| D3 | PUT は本文全体の置き換え。見積もり直しで維持コストを省略すると null にする | 要求ソースに指定がない。#1021 D3 と同じ |
| D4 | 判定の順は、リクエストの検証（400）→ 要求項目があるか（404）→ 所属チームの開発者か（403）→ 保存 | 役割の判定に要求項目の所属チームが要る |
| D5 | ポート `PriorityDecisionRoleCheck` に `isDeveloperOfTeam` を加え、productDiscovery の `PriorityDecisionRoleCheckImpl` で `ProductTeamRoles.teamMatches` と `ProductTeamRoles.isDeveloper` を使って実装する。開発者は「メンバーに含まれ、PO でも SM でもない従業員」。判定は `PriorityDecisionPermissions.requireDeveloperOfBacklogItemTeam`（操作名 "estimate cost"）で行う。既存の `isProductOwnerOrDeveloperOfTeam` は流用しない | M2。既存の開発者の定義と同じ意味にする |
| D6 | `undecided_ag.cost_estimates`: id BIGINT PK、backlog_item_id BIGINT NOT NULL（UNIQUE `uk_cost_estimates_backlog_item`）、implementation_cost INTEGER NOT NULL CHECK (>= 1)、maintenance_cost INTEGER CHECK (>= 1)、cost_unit VARCHAR(20) NOT NULL（CHECK で 2 つのコード値）、estimated_by BIGINT NOT NULL、estimated_at TIMESTAMP NOT NULL、version BIGINT NOT NULL DEFAULT 0、created_at・updated_at TIMESTAMP NOT NULL。FK は張らない | M3〜M7・M10、楽観ロックの規約。要求項目は別モジュールのテーブル |
| D7 | 定数 `COST_MIN`（1）・`COST_MAX`（`Integer.MAX_VALUE`）・`COST_INTEGER_DIGITS`（10）・`COST_UNIT_MAX_LENGTH`（20）を `CostEstimate` に置き、列定義・Bean Validation・テストはこれを参照する | ADR-002 |
| D8 | コストは API では BigDecimal で受け取り、`@NotNull`（実装コストのみ）・`@Min(COST_MIN)`・`@Max(COST_MAX)`・`@Digits(integer = COST_INTEGER_DIGITS, fraction = 0)` で検証してから `intValueExact` で整数にする。エンティティでも下限を検証する（IllegalArgumentException） | 小数を整数に切り詰めて受け付けないため（前例 `EvaluateValueRequest`）。上限を超える値で `intValueExact` が例外（500）にならないよう、変換の前に上限を検証する |
| D9 | 同時の見積もりで起きる version の競合と一意制約違反を、サービスで `CostEstimateConflictException` に変換し、409・`w.ag.pr.2009`（「コスト見積りはほかの操作で行われています」）にする。DB・ORM のメッセージは応答とログに含めない | 変換しないと評価基準の文言と ID（2003・2005）で返ってしまう。2006〜2008 とも区別する |
| D10 | 同じ値で見積もり直した場合も保存し、見積もり者・見積もり日時を更新して EVT-PR-006 を発行する | BUC-PR-02 制約2。#1020 D8・#1021 D10 と同じ |
| D11 | EVT-PR-006 は spi の `CostEstimated(costId, backlogItemId, implementationCost, maintenanceCost, costUnit, estimatedBy, estimatedAt)` とし、受信側は作らない。イベントと応答は保存したエンティティから作る | UC が求めるのは発行だけ。単位がないと受け取る側で整数の意味が定まらないため costUnit を含める（M5。EVT は正本ではない） |
| D12 | `estimate` と `reestimate` の中で見積もり日時を `truncatedTo(ChronoUnit.MICROS)` し、作成日時・更新日時も切り捨てた値にする | spec 注意事項（#1287）。PostgreSQL の timestamp はマイクロ秒までしか保持しない |
| D13 | 価値の評価・Kano 分類・リスク評価が先にあることを見積もりの条件にしない。優先順位の計算（UC-PR-008・009）は作らない | UC の前置条件は要求項目の存在だけ |
| D14 | コマンドコントローラ `CostEstimateCommandController` に GET を置かない | 参照の UC はスコープ外。コマンド系とクエリ系を混在させない |

## API

- `PUT /api/v1/backlog-items/{backlogItemId}/cost-estimate`
- 200: 保存したコスト見積り `{id, backlogItemId, implementationCost, maintenanceCost, costUnit, estimatedBy, estimatedAt}`（ID は文字列、costUnit はコード値、maintenanceCost は整数または null、estimatedAt はマイクロ秒精度）
- 400（`w.ag.pr.2001`）: 実装コストの省略・null（代替フロー3a）、実装コスト・維持コストの 0・負数・小数・上限超過・数値でない値、単位の省略・null・2 つのコード値以外（制約1）、操作者の省略・空白、数値でない ID、読めない本文
- 403（`w.ag.pr.2002`）: 操作者が要求項目の所属チームの開発者でない（PO、SM、チーム外、別チームの PO・開発者、チームのプロダクトが論理削除済みの場合を含む）。detail は「Only a developer of the team can estimate cost: team {id}」
- 404（`w.ag.pr.2004`）: 要求項目が存在しない（detail は「Backlog item not found: {id}」）
- 409（`w.ag.pr.2009`）: 同じ要求項目の見積もりと同時に保存して競合した
- エラー応答は RFC 9457（application/problem+json）で、スタックトレースを含めない

## 永続化

- `backend/src/main/resources/db/migration/ag/V20261227100000__add_cost_estimates_table.sql`（V20261226100000 の次。どの領域のフォルダにも同じ番号がないことを確かめた）
- エンティティ `CostEstimate`（spi、`@Version`）、リポジトリ `CostEstimateRepository`（`findByBacklogItemId`、`saveAndFlush`）
- テストのプロファイルは Hibernate の create-drop でスキーマを作るため、スクリプトの内容は `CostEstimateMigrationTest` で検証した。あわせて、postgres:17.0 のコンテナに ag のスクリプトを順に流し、このスクリプトが適用できること、境界の値（1・2147483647）と維持コストの NULL を受け付け、要求項目の重複・実装コストと維持コストの 0・実装コストの NULL・未知の単位・単位の NULL を拒否し、version の既定値が 0 であることを確かめた（既存の `V20261115140000__add_sprint_zero_to_existing_teams.sql` は単独のスキーマでは uuid へのキャストで失敗したが、このスクリプトは依存しない）

## Tidy First（振る舞いを変えない整理）

1. T1: `spi/PriorityScore.java` の Javadoc の「コスト・優先順位・計算日時は UC-PR-007〜008 で加える」を、優先順位と計算日時は UC-PR-008 で加え、コストはコスト見積り（INF-PR-05）として別に持つ旨に直した（M9）
2. T2: `PriorityDecisionPermissions` の、チームでの役割を判定して拒否する 2 つの書き方（PO だけ、PO または開発者）を private メソッド `requireTeamRole(hasRole, requiredRole, scrumTeamId, operation)` にまとめ、private メソッド `requireProductOwnerOfTeam` を削除した。拒否のメッセージ（「Only the product owner of the team can …: team N」「Only the product owner or a developer of the team can …: team N」）は変えていない
3. T3: UC を加えるたびに古くなる Javadoc の一覧（`PriorityDecisionBacklogItemQuery.findScrumTeamId`、`NotFoundExceptions.backlogItemOf`、`PriorityDecisionExceptionHandler` のクラスと `handleEntityNotFound`）を、「要求項目を対象にする操作」という書き方に直した

ワークフローの都合でテストを先に作成していたため、整理の後は `./gradlew :backend:compileJava` が通ることを確かめた。既存テストは、実装後に priorityDecision と RoleCheck の small テスト一式として通ることを確かめた。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の型（`CostUnit`、`CostEstimate`、`CostEstimated`、`EstimateCostCommand`、`EstimateCostCommandService`、`CostEstimateRepository`、`CostEstimateConflictException`、`CostEstimateCommandController`）とメソッド `isDeveloperOfTeam` の不足だけで失敗すること（Red、「シンボルを見つけられません」190 件。`-Xmaxerrs` を上げて全件を確かめた）を確かめた
- small: `CostUnitTest`（3 件）、`CostEstimateTest`（16 件）、`EstimateCostCommandServiceTest`（15 件）、`CostEstimateCommandControllerTest`（20 件）、`CostEstimateMigrationTest`（12 件）、`PriorityDecisionExceptionHandlerLoggingTest`（コスト見積りの 8 件を追加）、`PriorityDecisionRoleCheckImplTest`（開発者の判定の 5 件を追加）
- medium（Testcontainers）: `EstimateCostMediumTest`（17 件。開発者の登録、維持コストの省略、2 つの単位、上限の値、EVT-PR-006 の受信、応答・イベント・DB の見積もり日時の一致、見積もり直しで行が 1 つのまま、省略した維持コストが null になること、priority_scores・risk_assessments を書き換えないこと、400、見積もり済みの行が 400 で変わらないこと、403 の 5 種類と論理削除済みプロダクト、404）
- アサーションは AssertJ のみ
- 実装後（Green）の確認結果: 「確認結果」の節に記録する
- 誤実装を入れて、識別テストが意図した理由で失敗することを確かめた（作業ツリーの使い捨てのコピーで 1 つずつ入れ、`./gradlew :backend:test --tests 'undecided.agiloom.priorityDecision.*' --tests '*PriorityDecisionRoleCheckImplTest' --rerun` で確かめた後にコピーを削除した）
  - `PriorityDecisionPermissions` で開発者だけの判定の代わりに PO または開発者の判定（`isProductOwnerOrDeveloperOfTeam`）を使う: `EstimateCostCommandServiceTest` の 14 件が失敗した
  - ポートの実装で PO も開発者とみなす: `PriorityDecisionRoleCheckImplTest` の PO・SM・チーム外のテストが失敗した
  - `reestimate` の切り捨てを外す: `CostEstimateTest` と `EstimateCostCommandServiceTest` の計 4 件が失敗した
  - 見積もり直しで、省略した維持コストに前回の値を残す: `CostEstimateTest` と `EstimateCostCommandServiceTest` の計 2 件が失敗した
  - `estimate` で実装コストの下限を検証しない: `CostEstimateTest` の 1 件が失敗した
  - リクエストの実装コストから `@Digits(fraction = 0)` を外す: `CostEstimateCommandControllerTest` の小数のテストが失敗した
  - リクエストの実装コストから `@Max` を外す: `CostEstimateCommandControllerTest` の上限超過のテストが失敗した
  - 保存する前のエンティティからイベントを作る: `EstimateCostCommandServiceTest.shouldPublishFromSavedEntity` が失敗した
  - 競合を 2008 で記録する: `PriorityDecisionExceptionHandlerLoggingTest` の 1 件が失敗した
  - 例外ハンドラの `assignableTypes` からコントローラを外す: `CostEstimateCommandControllerTest` と `PriorityDecisionExceptionHandlerLoggingTest` の計 21 件が失敗した
  - マイグレーションの維持コストの CHECK を外す: `CostEstimateMigrationTest` の 1 件が失敗した

## 確認結果

- `./gradlew :backend:compileJava :backend:compileTestJava`: 成功（NullAway のエラーなし）
- `./gradlew :backend:test --tests 'undecided.agiloom.priorityDecision.*' --tests '*PriorityDecisionRoleCheckImplTest' --tests '*ReleasePlanningRoleCheckImplTest'`: 479 件、失敗 0
- `./gradlew :backend:mediumTest --tests 'undecided.agiloom.priorityDecision.*'`: EstimateCost 17・EvaluateRisk 16・ClassifyKanoCategory 16・EvaluateValue 11・DefineEvaluationCriteria 17・UpdateEvaluationCriteria 15・ViewEvaluationCriteria 8 件、失敗 0
- `./gradlew :backend:sensorTest --rerun`（ArchitectureTest・ModulithTest）: 17 件、失敗 0、スキップ 1（既存の `@Disabled`）
- `./gradlew :backend:test --rerun`: 6198 件、失敗 0、スキップ 1

## スコープ外

- `UC-PR-007 Kano評価を実施する.md` の機能（M1）
- 備考・状態の列（M6・M7）
- PO によるコスト見積り（M2）
- コスト見積りの参照 API と EVT-PR-006 の受信側（D11）
- priority_scores へのコストの反映、優先順位の計算（M9・D13、UC-PR-008・009 の範囲）
- SCR-010 の画面と api-gateway のルーティング（既存の priorityDecision の API にもない）
