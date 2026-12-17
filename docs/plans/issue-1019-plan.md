# Issue #1019 UC-PR-004 価値を評価する 実装計画

## 対象

- UC-PR-004「価値を評価する」（RDRA: AG-03 優先順位決定、BUC-PR-02）
- 関連アクター: ACT-02（プロダクトオーナー）
- 前置条件: 評価対象の要求項目が存在すること
- 基本フロー: 2〜3. 要求項目に価値スコアを入力する → 4. 保存する → 5. 優先順位スコア（INF-PR-02）を更新する → 6. 完了メッセージ
- 代替フロー 3a: スコアが範囲外ならエラー
- 後置条件: INF-PR-02 が更新され、EVT-PR-003「価値が評価された」が発行される（基本フロー5 の完了後）
- 制約1: 価値スコアは 1〜10

## 前提

- 仕様: `spec1019-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-03 優先順位決定/03.システム境界/01.ユースケース/UC-PR-004 価値を評価する.md`
- BUC-PR-02（アクティビティ1「価値評価」の担当は ACT-02、アクティビティ6「評価結果の更新」、制約2「評価を行った担当者・日時を記録する」、関連状態は未評価・評価中・評価済み）
- INF-PR-02 優先順位スコア（スコアID、要求項目ID、価値スコア Integer 1〜10、Kanoカテゴリ、リスクレベル、コスト見積り、優先順位、計算日時、決定日時、備考。単一性「1つの優先順位スコアは1つの要求項目の評価結果」。状態遷移「未評価 → 評価中」のトリガーは UC-PR-004）
- EVT-PR-003 価値が評価された（ペイロード scoreId・requirementId・valueScore・evaluatedBy・evaluatedAt、権限要件「プロダクトオーナーのみ」。正本ではない）
- #1016〜#1018 の計画（`docs/plans/issue-1016-plan.md`・`issue-1017-plan.md`・`issue-1018-plan.md`）の権限の判定、RFC 9457、メッセージID付きの WARN、楽観ロックの 409、テストの方針を引き継ぐ
- 要求項目は requirementBacklog の `BacklogItem`。SCR-010 は Product Backlog の画面で、要求項目名の最大 200 文字が `BacklogItem.TITLE_MAX_LENGTH` と一致する。`BacklogItem` が持つのは所属チームの ID（`scrumTeamId`）だけで、プロダクトの ID は持たない
- 項目辞書（`2_RDRASpec/項目辞書.md`）の対象は AG-01 だけで、物理データモデル（`2_RDRASpec/物理データモデル.md`）にも AG-03 の定義はない

## RDRA の矛盾の解決

| # | 矛盾 | 解決 | 根拠 |
|---|------|------|------|
| M1 | UC-PR-004 に 2 つのファイルがある（価値を評価する／判断理由を記録する） | 正本は「価値を評価する.md」。「判断理由を記録する.md」（BUC-PR-03、SCR-012、INF-PR-05、EVT-PR-003 判断理由が記録された）は別の機能として対象外 | spec の UC 定義、Issue の題名、BUC-PR-02 の関連 UC、EVT-PR-003 価値が評価された の関連 UC がすべて「価値を評価する」と一致する |
| M2 | spec は「判断理由の扱いは UC 記述と項目辞書に従う」とするが、UC（価値を評価する）に判断理由の入力がない | 判断理由は受け取らない | 必須性の正本は UC（spec の優先順位3） |
| M3 | INF-PR-02 は Kano・リスク・コスト・優先順位・計算日時も必須とする | 今回のテーブルは価値スコアと評価の記録だけを持つ。ほかの属性は UC-PR-005〜008 で列を加える | 物理データモデルに定義がなく、この UC では値を決められない |
| M4 | 論理データモデルの EvaluationResult.value は Double、INF・SCR・EVT は Integer 1〜10 | 1〜10 の整数にする | INF-PR-02 と UC 制約1 |
| M5 | 状態の初期値が項目辞書にない | コード値は `EVALUATING`（評価中）だけにし、未評価はスコアがないことで表す | INF-PR-02 の状態遷移、#1016 M4 と同じ表し方 |
| M6 | 列と桁数が項目辞書・物理データモデルにない | D5・D6 で決める | spec「計画で決めて記録する」 |
| M7 | EVT-PR-003 のフィールド名が requirementId | `backlogItemId` にし、Javadoc に「要求項目 = バックログアイテム」と書く | EVT は正本ではないため、システム内の識別子に合わせる |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | `PUT /api/v1/backlog-items/{backlogItemId}/value-score`。本文は `{"actorEmployeeId":"…","valueScore":7}`。登録・更新とも 200 を返し、応答は `{id, backlogItemId, valueScore, status, evaluatedBy, evaluatedAt}`（ID は文字列）。価値スコアは `BigDecimal` で受け取り、`@NotNull`・`@Min`・`@Max`・`@Digits(integer = 2, fraction = 0)` で検証してから `intValueExact()` で整数にする | 要求項目に 1 つのスコアを冪等に設定する。パスは requirementBacklog の API に合わせる。Jackson の設定によらず、5.5 を 5 に丸めずに 400 にできる |
| D2 | 判定の順は、リクエストの検証（400）→ 要求項目があるか（404）→ 所属チームの PO か（403）→ ドメインの範囲検証（400） | PO の判定に要求項目の所属チームが要る。評価基準の操作（#1016 D8、403 → 404）と順が違う |
| D3 | ポート `PriorityDecisionBacklogItemQuery.findScrumTeamId(SnowflakeId)`（`Optional<SnowflakeId>`）を priorityDecision の spi に置き、実装 `PriorityDecisionBacklogItemQueryImpl` を requirementBacklog の internal に置く（パッケージプライベート、`@Service`、`@Transactional(readOnly = true)`） | priorityDecision の方針「spi のポートで照会し、実装は情報を管理するモジュールの側に置く」。priorityDecision は他の agiloom モジュールに依存しないため循環しない。バックログアイテムの作成イベントがないため、射影は採らない |
| D4 | `PriorityDecisionRoleCheck.isProductOwnerOfTeam(scrumTeamId, employeeId)` を加え、`PriorityDecisionPermissions.requireProductOwnerOfTeam` で使う。実装はチームがあり、そのプロダクトが論理削除されておらず、チームの PO であるときだけ true（productDiscovery の `ProductTeamRoles.teamMatches`） | プロダクト単位で判定すると、要求項目がそのプロダクトに属するかを別に確かめなければ別プロダクトの PO が評価できてしまう。requirementBacklog もチームの PO で判定している。削除済みプロダクトの扱いは既存の `isProductOwner` にそろえる |
| D5 | `undecided_ag.priority_scores`: id BIGINT PK、backlog_item_id BIGINT NOT NULL（UNIQUE `uk_priority_scores_backlog_item`）、value_score SMALLINT NOT NULL（CHECK 1〜10）、status VARCHAR(20) NOT NULL（CHECK IN ('EVALUATING')）、evaluated_by BIGINT NOT NULL、evaluated_at TIMESTAMP NOT NULL、version BIGINT NOT NULL DEFAULT 0、created_at・updated_at TIMESTAMP NOT NULL。FK は張らない | M3・M5・M6、INF-PR-02 単一性、BUC-PR-02 制約2、楽観ロックの規約。要求項目は別モジュールのテーブル |
| D6 | `PriorityScore` に定数 `VALUE_SCORE_MIN = 1`・`VALUE_SCORE_MAX = 10`・`STATUS_MAX_LENGTH = 20` を置き、検証・列定義・API・テストはこれを参照する | ADR-002 |
| D7 | 同時の評価で起きる version の競合（`OptimisticLockingFailureException`）と、初めての評価の同時登録による一意制約違反（`DataIntegrityViolationException`）を、サービスで `PriorityScoreConflictException` に変換し、409・`w.ag.pr.2006` にする。DB・ORM のメッセージは応答とログに含めない | 既存のハンドラはこの 2 つの例外を評価基準の文言とメッセージID（2005・2003）で返すため、変換しないと文言も ID も誤る |
| D8 | メッセージID は変えずに、`log-messages.properties` の文言をモジュール全体で通じる表現にした。2001「優先順位決定の入力が不正です」、2002「優先順位決定の操作の権限がありません」、2004「優先順位決定の対象が見つかりません」。2006「価値スコアはほかの操作で評価されています」を加えた。2003・2005 は評価基準だけに使うため変えない | #1017 D10 と同じ扱い。価値の評価の 400・403・404 で「評価基準」と記録しないため。既存テストが確かめているのは ID と未登録でないことだけ。`issue-1018-plan.md` N3 の 2004 の文言は #1018 時点の記録 |
| D9 | 同じ値で評価し直した場合も保存し、評価者・評価日時を更新して EVT-PR-003 を発行する | BUC-PR-02 制約2。#1017 D7 と同じ |
| D10 | EVT-PR-003 は spi の `ValueEvaluated(scoreId, backlogItemId, valueScore, evaluatedBy, evaluatedAt)` とし、受信側は作らない | UC が求めるのは発行だけで、履歴の参照の要求はない |
| D11 | 評価基準が定義済みであることを前提にしない | UC の前置条件は要求項目の存在だけ |
| D12 | 要求項目の状態で評価を制限しない | 同上 |
| D13 | サービスは保存したエンティティを返し、コントローラはそこから応答を作る（読み直しの QueryService は作らない） | 評価の応答に要るのは保存した値だけで、参照の UC はスコープ外。コマンドコントローラに GET を置かない |

## API

- `PUT /api/v1/backlog-items/{backlogItemId}/value-score`
- 200: 保存した優先順位スコア（id・backlogItemId・evaluatedBy は文字列、valueScore は数値、status は `EVALUATING`、evaluatedAt）
- 400（`w.ag.pr.2001`）: 価値スコアの省略・null・範囲外・小数・数値でない値、操作者の省略・空白、数値でない ID、読めない本文
- 403（`w.ag.pr.2002`）: 操作者が要求項目の所属チームの PO でない（チームのプロダクトが論理削除済みの場合を含む）
- 404（`w.ag.pr.2004`）: 要求項目が存在しない（detail は「Backlog item not found: {id}」）
- 409（`w.ag.pr.2006`）: 同じ要求項目の評価と同時に保存して競合した
- エラー応答は RFC 9457（application/problem+json）で、スタックトレースを含めない

## 永続化

- `backend/src/main/resources/db/migration/ag/V20261224100000__add_priority_scores_table.sql`（V20261223100000 の次。Flyway の locations はすべての領域のフォルダを含むため、ほかのフォルダとも重複しないことを確かめた）
- エンティティ `PriorityScore`（spi、`@Version`）、リポジトリ `PriorityScoreRepository`（`findByBacklogItemId`、`saveAndFlush`）

## Tidy First（振る舞いを変えない整理）

1. T1: `priorityDecision/package-info.java` の Javadoc に、照会する他モジュールの情報として要求項目（requirementBacklog）を加え、情報ごとの用途を箇条書きにした
2. T2: `PriorityDecisionRoleCheck` と `PriorityDecisionPermissions` のクラス Javadoc を、判定の単位（プロダクト・スクラムチーム）と使う操作をメソッドごとに書く形にした
3. T3: `PriorityDecisionPermissions.requireProductOwner` の拒否の例外の生成を、private static の `denied(reason, target)` に抽出した。文言（「Only the product owner of the product can …: product {id}」）は変えていない

ワークフローの都合でテストを先に作成していたため、整理の後は `./gradlew :backend:compileJava` が通ることを確かめた。既存テストは、テストのコンパイルが新しいテスト（Red）で失敗するため、実装後に priorityDecision の small テスト一式として通ることを確かめた。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の型・メソッド（`PriorityScore`、`PriorityScoreStatus`、`ValueEvaluated`、`PriorityDecisionBacklogItemQuery`、`isProductOwnerOfTeam`、`EvaluateValueCommand`、`EvaluateValueCommandService`、`PriorityScoreRepository`、`PriorityScoreConflictException`、`PriorityScoreCommandController`、`PriorityDecisionBacklogItemQueryImpl`）の不足だけで失敗すること（Red）を確かめた
- small: `PriorityScoreTest`（11 件）、`PriorityScoreStatusTest`（3 件）、`EvaluateValueCommandServiceTest`（16 件）、`PriorityScoreCommandControllerTest`（16 件）、`PriorityScoreMigrationTest`（9 件）、`PriorityDecisionBacklogItemQueryImplTest`（2 件）、`PriorityDecisionRoleCheckImplTest`（チーム単位の 5 件を追加）、`PriorityDecisionExceptionHandlerLoggingTest`（価値の評価の 6 件を追加）
- medium（Testcontainers）: `EvaluateValueMediumTest`（11 件。登録、EVT-PR-003 の受信、評価し直しで行が 1 つのまま、境界値、`BacklogItem.value` を書き換えないこと、400、評価済みの行が 400 で変わらないこと、403 の 5 種類、404）
- アサーションは AssertJ のみ
- 実装後（Green）の確認結果
  - `./gradlew :backend:test --tests 'undecided.agiloom.priorityDecision.*' --tests …PriorityDecisionRoleCheckImplTest --tests …ReleasePlanningRoleCheckImplTest --tests …PriorityDecisionBacklogItemQueryImplTest`: 266 件、失敗 0
  - `./gradlew :backend:mediumTest --tests undecided.agiloom.priorityDecision.internal.EvaluateValueMediumTest --tests …UpdateEvaluationCriteriaMediumTest --tests …DefineEvaluationCriteriaMediumTest --tests …ViewEvaluationCriteriaMediumTest`: 11・15・17・8 件、失敗 0
  - `./gradlew :backend:sensorTest`（ArchitectureTest・ModulithTest）: 失敗 0、スキップ 1
  - mediumTest の `--tests` は完全修飾名で指定する（#1018 の記録）
- 誤実装を入れて、識別テストが意図した理由で失敗することを確かめた（確かめた後に元へ戻した）
  - `assignableTypes` から `PriorityScoreCommandController` を外す: `PriorityScoreCommandControllerTest` と `PriorityDecisionExceptionHandlerLoggingTest` の計 17 件が失敗した
  - 2004 の文言を「評価基準が定義されていません」に戻す: `PriorityDecisionExceptionHandlerLoggingTest.shouldWarnOnBacklogItemNotFound` が失敗した

## スコープ外

- `UC-PR-004 判断理由を記録する.md` の機能（M1）と判断理由の入力（M2）
- Kano・リスク・コスト・優先順位・計算日時の列と計算（M3、UC-PR-005〜008）
- SCR-010 の画面と評価完了メッセージ
- 価値スコアの参照 API
- EVT-PR-003 の受信側と評価履歴の参照（D10）
- api-gateway のルーティング（既存の評価基準 API にもない）
- 共通の `ResultMessagesLoggingInterceptor` が業務例外を ERROR で記録する既存の挙動（#1016 でも変えていない）
