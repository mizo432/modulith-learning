# Issue #1020 UC-PR-005 Kano分類を行う 実装計画

## 対象

- UC-PR-005「Kano分類を行う」（RDRA: AG-03 優先順位決定、BUC-PR-02）
- 関連アクター: ACT-02（プロダクトオーナー）
- 前置条件: ログインしていること、分類対象の要求項目が存在すること
- 基本フロー: 2. 要求項目を選ぶ → 3. カテゴリを選ぶ → 4. 保存する → 5. Kano分類結果（INF-PR-03）を登録する → 6. 完了メッセージ
- 代替フロー 3a: カテゴリが未選択ならエラー
- 後置条件: INF-PR-03 が登録され、EVT-PR-004「Kano分類が行われた」が発行される（基本フロー5 の完了後）
- 制約1: カテゴリは 5 つから選ぶ

## 前提

- 仕様: `spec1020-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-03 優先順位決定/03.システム境界/01.ユースケース/UC-PR-005 Kano分類を行う.md`
- BUC-PR-02（アクティビティ2「Kano分類評価」の担当は ACT-02、アクティビティ6「評価結果の更新」、制約2「評価を行った担当者・日時を記録する」）
- INF-PR-03 Kano分類結果（Kano結果ID・要求項目ID・Kanoカテゴリ（Enum）・評価者・評価日時は必須、備考は任意。単一性「1つのKano分類結果は1つの要求項目のKano評価結果」。状態遷移「未分類 → 分類済み」「分類済み → 分類済み」のトリガーは UC-PR-005）
- INF-PR-10 Kanoカテゴリ（対照表。保存先は「DB and enum」）
- BR-PR-03「1 つの要求項目は 1 つの Kano カテゴリのみを持つ」
- EVT-PR-004 Kano分類が行われた（ペイロード kanoResultId・requirementId・kanoCategory・evaluatedBy・evaluatedAt、権限要件「プロダクトオーナーのみ」。正本ではない）
- #1019 の計画（`docs/plans/issue-1019-plan.md`）の権限の判定（チーム単位の PO）、判定の順（404 → 403）、RFC 9457、メッセージID付きの WARN、同時の保存の 409 への変換、評価し直しでも発行する方針を引き継ぐ
- 項目辞書（`2_RDRASpec/項目辞書.md`）と物理データモデル（`2_RDRASpec/物理データモデル.md`）の対象は AG-01 だけで、AG-03 の定義はない。近い定義として AG-01 の Kano 分類（項目辞書 2.8、VARCHAR(20)、コード値 MUST_BE／ONE_DIMENSIONAL／ATTRACTIVE／INDIFFERENT／REVERSE）がある
- 日時のマイクロ秒への切り捨ては #1287 の修正パターン（spec の実装方針）。このブランチには #1287 の変更が含まれないため、今回の集約に対して適用する

## RDRA の矛盾の解決

| # | 矛盾 | 解決 | 根拠 |
|---|------|------|------|
| M1 | UC-PR-005 に 2 つのファイルがある（Kano分類を行う／判断理由を参照する） | 正本は「Kano分類を行う.md」。「判断理由を参照する.md」（BUC-PR-03、SCR-012、INF-PR-05）は別の機能として対象外 | spec の UC 定義、Issue の題名、BUC-PR-02 の関連 UC が「Kano分類を行う」と一致する |
| M2 | spec は「判断理由の扱いは UC 記述と項目辞書に従う」とするが、UC に判断理由の入力がない。INF-PR-03 には任意の備考がある | 判断理由も備考も受け取らない | 必須性の正本は UC（spec の優先順位3）で、UC の入力はカテゴリだけ。項目辞書に桁数の定義もない |
| M3 | INF-PR-02（優先順位スコア）は Kano カテゴリを属性に持つ一方、INF-PR-03 は独自の ID・評価者・評価日時を持つ別の情報。#1019 M3 は「Kano は priority_scores に列を加える」としていた | 別テーブル `kano_classification_results` に持ち、priority_scores は変えない。#1019 M3 の予定はこの計画で置き換える | INF-PR-03・EVT-PR-004 に独自の ID があり、ER 図でも別のエンティティ。priority_scores.value_score は NOT NULL のため、列を加えると価値の評価の前に分類できず前置条件に反する |
| M4 | AG-03 に Kano カテゴリのコード値・桁数の定義がない | MUST_BE／ONE_DIMENSIONAL／ATTRACTIVE／INDIFFERENT／REVERSE、VARCHAR(20) | 項目辞書 2.8、物理データモデル 3 章（spec の優先順位1・2） |
| M5 | INF-PR-10 の保存先が「DB and enum」 | DB にマスタを作らず、enum（`KanoCategory`）と CHECK 制約で表す | 優先順位の計算（RL-PR-01）の分岐に使う区分値のため ADR-003 に従う。ADR-004 のカテゴリーではない |
| M6 | INF-PR-03 の属性に状態がない | 状態の列は持たない。分類結果がなければ未分類、あれば分類済み | 項目辞書にも INF-PR-03 の属性にも状態の定義がない |
| M7 | EVT-PR-004 のフィールド名が requirementId | `backlogItemId` にし、Javadoc に「要求項目 = バックログアイテム」と書く | #1019 M7 と同じ扱い。EVT は正本ではない |
| M8 | AG-03 のテーブル定義がない | D5・D6 で決める | spec「計画で決めて記録する」 |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | spi に集約 `KanoClassificationResult` と区分値 `KanoCategory`（MUST_BE「当たり前品質」、ONE_DIMENSIONAL「一元品質」、ATTRACTIVE「魅力的品質」、INDIFFERENT「無関心品質」、REVERSE「逆品質」、`label()`）を置く | INF-PR-03・INF-PR-10、ADR-003。productDiscovery の `KanoClassification` や requirementBacklog の `QualityCategory`（REVERSE がない）は他モジュールの型のため使わない。エンティティ名は productDiscovery の enum と取り違えないよう、用語集の英名「Kano Classification Result」に合わせる |
| D2 | `PUT /api/v1/backlog-items/{backlogItemId}/kano-category`。本文は `{"actorEmployeeId":"…","kanoCategory":"ATTRACTIVE"}`。初めての分類・分類し直しとも 200 を返し、応答は `{id, backlogItemId, kanoCategory, evaluatedBy, evaluatedAt}`（ID は文字列） | 要求項目に 1 つの分類結果を冪等に設定する。パスは価値の評価（#1019 D1）にそろえる。完了メッセージ（基本フロー6）は 200 の応答で表す |
| D3 | 判定の順は、リクエストの検証（400）→ 要求項目があるか（404）→ 所属チームの PO か（403）→ 保存 | PO の判定に要求項目の所属チームが要る（#1019 D2 と同じ） |
| D4 | 既存のポート `PriorityDecisionBacklogItemQuery.findScrumTeamId` と `PriorityDecisionRoleCheck.isProductOwnerOfTeam` を再利用し、`PriorityDecisionPermissions.requireProductOwnerOfBacklogItemTeam`（Tidy T2）で判定する。操作名は "classify kano category" | 他モジュールのデータは spi のポートで照会する。ポートとその実装（requirementBacklog・productDiscovery）は変えない |
| D5 | `undecided_ag.kano_classification_results`: id BIGINT PK、backlog_item_id BIGINT NOT NULL（UNIQUE `uk_kano_classification_results_backlog_item`）、kano_category VARCHAR(20) NOT NULL（CHECK で 5 つのコード値）、evaluated_by BIGINT NOT NULL、evaluated_at TIMESTAMP NOT NULL、version BIGINT NOT NULL DEFAULT 0、created_at・updated_at TIMESTAMP NOT NULL。FK は張らない | M3〜M6・M8、INF-PR-03 単一性、BR-PR-03、BUC-PR-02 制約2、楽観ロックの規約。要求項目は別モジュールのテーブル |
| D6 | `KanoClassificationResult.KANO_CATEGORY_MAX_LENGTH = 20` を置き、列定義とテストはこれを参照する | ADR-002 |
| D7 | 同時の分類で起きる version の競合（`OptimisticLockingFailureException`）と、初めての分類の同時登録による一意制約違反（`DataIntegrityViolationException`）を、サービスで `KanoClassificationConflictException` に変換し、409・`w.ag.pr.2007`（「Kano分類はほかの操作で行われています」）にする。DB・ORM のメッセージは応答とログに含めない | 既存のハンドラはこの 2 つの例外を評価基準の文言とメッセージID（2005・2003）で返すため、変換しないと文言も ID も誤る。価値の評価の 2006 とも区別する |
| D8 | 同じカテゴリで分類し直した場合も保存し、評価者・評価日時を更新して EVT-PR-004 を発行する | BUC-PR-02 制約2。#1019 D9 と同じ |
| D9 | EVT-PR-004 は spi の `KanoClassified(kanoResultId, backlogItemId, kanoCategory, evaluatedBy, evaluatedAt)` とし、受信側は作らない | UC が求めるのは発行だけ |
| D10 | `classify` と `reclassify` の中で評価日時を `truncatedTo(ChronoUnit.MICROS)` し、作成日時・更新日時も切り捨てた値にする。イベントと応答は保存したエンティティから作る | spec の実装方針（#1287 の修正パターン）。PostgreSQL の timestamp はマイクロ秒までしか保持しないため、DB の往復で応答・イベントの日時が変わるのを防ぐ |
| D11 | 価値の評価や評価基準が先にあることを分類の条件にせず、要求項目の状態でも制限しない | UC の前置条件は要求項目の存在だけ |
| D12 | サービスは保存したエンティティを返し、コントローラはそこから応答を作る。コマンドコントローラに GET を置かない | 参照の UC はスコープ外。コマンド系とクエリ系を混在させない（spec） |

## API

- `PUT /api/v1/backlog-items/{backlogItemId}/kano-category`
- 200: 保存した Kano 分類結果（id・backlogItemId・evaluatedBy は文字列、kanoCategory はコード値、evaluatedAt はマイクロ秒精度）
- 400（`w.ag.pr.2001`）: Kano カテゴリの省略・null（代替フロー3a）、5 つのコード値以外（制約1）、操作者の省略・空白、数値でない ID、読めない本文
- 403（`w.ag.pr.2002`）: 操作者が要求項目の所属チームの PO でない（チームのプロダクトが論理削除済みの場合を含む）
- 404（`w.ag.pr.2004`）: 要求項目が存在しない（detail は「Backlog item not found: {id}」）
- 409（`w.ag.pr.2007`）: 同じ要求項目の分類と同時に保存して競合した
- エラー応答は RFC 9457（application/problem+json）で、スタックトレースを含めない

## 永続化

- `backend/src/main/resources/db/migration/ag/V20261225100000__add_kano_classification_results_table.sql`（V20261224100000 の次。Flyway の locations はすべての領域のフォルダを含むため、ほかのフォルダとも重複しないことを確かめた）
- エンティティ `KanoClassificationResult`（spi、`@Version`）、リポジトリ `KanoClassificationResultRepository`（`findByBacklogItemId`、`saveAndFlush`）

## Tidy First（振る舞いを変えない整理）

1. T1: `spi/PriorityScore.java` の Javadoc の「Kano…は UC-PR-005〜008 で加える（M3）」を、Kano カテゴリは Kano 分類結果（INF-PR-03）として別に持つ旨に直した（#1019 M3 の予定を M3 で置き換えたため）。リスク・コスト・優先順位・計算日時の記述は残した
2. T2: 価値の評価サービスの「要求項目の照会（404）→ 所属チームの PO の判定（403）」を、`PriorityDecisionPermissions.requireProductOwnerOfBacklogItemTeam` に抽出した。404 → 403 の順と文言は変えていない。`requireProductOwnerOfTeam` は呼び出し元がこのクラスの中だけになったため private にした
3. T3: 要求項目の照会と所属チームの PO の判定の Javadoc（`PriorityDecisionBacklogItemQuery`、`PriorityDecisionRoleCheck.isProductOwnerOfTeam`、`PriorityDecisionPermissions`、`NotFoundExceptions.backlogItemOf`、モジュールの `package-info.java`）を、価値の評価に限らない書き方に直した

ワークフローの都合でテストを先に作成していたため、整理の後は `./gradlew :backend:compileJava` が通ることを確かめた。既存テストは、テストのコンパイルが新しいテスト（Red）で失敗するため、実装後に priorityDecision の small テスト一式として通ることを確かめた。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の型（`KanoCategory`、`KanoClassificationResult`、`KanoClassified`、`ClassifyKanoCategoryCommand`、`ClassifyKanoCategoryCommandService`、`KanoClassificationResultRepository`、`KanoClassificationConflictException`、`KanoClassificationResultCommandController`）の不足だけで失敗すること（Red、「シンボルを見つけられません」99 件）を確かめた
- small: `KanoCategoryTest`（3 件）、`KanoClassificationResultTest`（10 件）、`ClassifyKanoCategoryCommandServiceTest`（13 件）、`KanoClassificationResultCommandControllerTest`（12 件）、`KanoClassificationResultMigrationTest`（8 件）、`PriorityDecisionExceptionHandlerLoggingTest`（Kano 分類の 7 件を追加）
- medium（Testcontainers）: `ClassifyKanoCategoryMediumTest`（16 件。登録、EVT-PR-004 の受信、応答・イベント・DB の評価日時の一致、分類し直しで行が 1 つのまま、同じカテゴリでの分類し直し、5 カテゴリ、価値の評価なしでの分類、priority_scores と BacklogItem を書き換えないこと、400、分類済みの行が 400 で変わらないこと、403 の 5 種類、404）
- アサーションは AssertJ のみ
- 実装後（Green）の確認結果
  - `./gradlew :backend:test --tests 'undecided.agiloom.priorityDecision.*'`: 263 件、失敗 0
  - `./gradlew :backend:mediumTest --tests 'undecided.agiloom.priorityDecision.*'`: ClassifyKanoCategory 16・EvaluateValue 11・DefineEvaluationCriteria 17・UpdateEvaluationCriteria 15・ViewEvaluationCriteria 8 件、失敗 0
  - `./gradlew :backend:sensorTest`（ArchitectureTest・ModulithTest）: 17 件、失敗 0、スキップ 1（既存の `@Disabled`）
  - `./gradlew :backend:test --rerun`: 6036 件、失敗 0、スキップ 1
  - mediumTest の `--tests` は完全修飾名またはパッケージのパターンで指定する（#1018 の記録）
- 誤実装を入れて、識別テストが意図した理由で失敗することを確かめた（確かめた後に元へ戻した）
  - `assignableTypes` から `KanoClassificationResultCommandController` を外す: `KanoClassificationResultCommandControllerTest` と `PriorityDecisionExceptionHandlerLoggingTest` の計 15 件が失敗した
  - `reclassify` の切り捨てを外す: `KanoClassificationResultTest` と `ClassifyKanoCategoryCommandServiceTest` の計 4 件が失敗した
- この環境のシステム時計はマイクロ秒精度のため、medium テストだけでは切り捨ての有無を検出できない。切り捨ては small テスト（ナノ秒を含む日時・Clock）で検出する

## スコープ外

- `UC-PR-005 判断理由を参照する.md` の機能（M1）と、判断理由・備考の入力（M2）
- SCR-010 の画面（Kano カテゴリの選択 UI、「Kano分類を行う」ボタン、完了メッセージ）
- Kano 分類結果の参照 API と EVT-PR-004 の受信側（D9）
- priority_scores への Kano の反映と優先順位の計算（UC-PR-008 などの範囲）
- 既存の `PriorityScore`・`EvaluationCriteria` へのマイクロ秒の切り捨て（spec の指示は今回の集約に対するもの。EvaluationCriteria は #1287 で修正済み）
- api-gateway のルーティング（既存の priorityDecision の API にもない）
