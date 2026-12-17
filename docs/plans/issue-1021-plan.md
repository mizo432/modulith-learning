# Issue #1021 UC-PR-006 リスクを評価する 実装計画

## 対象

- UC-PR-006「リスクを評価する」（RDRA: AG-03 優先順位決定、BUC-PR-02）
- 関連アクター: ACT-02（プロダクトオーナー）・ACT-04（開発者）
- 前置条件: ログインしていること、要求項目が存在すること
- 基本フロー: 2. 要求項目を選ぶ → 3. 発生確率と影響度を評価する → 4. リスクレベル（高・中・低）を設定する → 5. 保存する → 6. リスク評価結果（INF-PR-04）を登録する → 7. 完了メッセージ
- 代替フロー 4a: リスクレベルが未設定ならエラー
- 後置条件: INF-PR-04 が登録され、EVT-PR-005「リスクが評価された」が発行される（基本フロー6 の完了後）
- 制約1: リスクレベルは高・中・低から選ぶ

## 前提

- 仕様: `spec1021-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-03 優先順位決定/03.システム境界/01.ユースケース/UC-PR-006 リスクを評価する.md`（M1）
- BUC-PR-02（アクティビティ3「リスク評価」の担当は ACT-02・ACT-04、アクティビティ6「評価結果の更新」、制約2「評価者・日時を記録する」）
- INF-PR-04 リスク評価結果（リスクID・要求項目ID・リスク内容（必須）・発生確率 Double（0〜1）・影響度 Double（1〜10）・リスクレベル Enum・特定者・特定日時・更新日時・備考。状態は 未特定／特定済み／対応中／解決済み）
- INF-PR-11 リスクレベル（高・中・低の対照表）
- EVT-PR-005 リスクが評価された（ペイロード riskId・requirementId・riskLevel・evaluatedBy・evaluatedAt、権限要件「プロダクトオーナー・開発者」。正本ではない）
- #1019・#1020 の計画（`docs/plans/issue-1019-plan.md`、`docs/plans/issue-1020-plan.md`）の、チーム単位の権限の判定、判定の順（404 → 403）、RFC 9457、メッセージID付きの WARN、同時の保存の 409 への変換、評価し直しでも発行する方針、日時のマイクロ秒への切り捨てを引き継ぐ
- 項目辞書（`2_RDRASpec/項目辞書.md`）と物理データモデル（`2_RDRASpec/物理データモデル.md`）に、リスク・発生確率・影響度の定義はない

## RDRA の矛盾の解決

| # | 矛盾 | 解決 | 根拠 |
|---|------|------|------|
| M1 | spec が UC 定義として示す `UC-PR-006 Kano質問票を作成する.md` の内容は Kano 質問票（ACT-02、SCR-012、INF-PR-02、EVT-PR-004）である | 正本は同じフォルダの `UC-PR-006 リスクを評価する.md`。Kano 質問票は対象外 | Issue の題名、spec の関連アクター（ACT-02・ACT-04）と目的に一致する |
| M2 | INF-PR-04 はリスク内容を必須にしているが、UC-PR-006 にリスク内容の入力がない（入力するのは UC-PR-013） | リスク内容・備考・判断理由は受け取らず、列も作らない | 必須性の正本は UC（spec の優先順位3）。#1020 M2 と同じ扱い |
| M3 | 発生確率・影響度は INF-PR-04 では必須だが、UC の制約で必須なのはリスクレベルだけ | リスクレベルは必須。発生確率（0〜1）と影響度（1〜10）は任意で受け付けて保存し、値があるときだけ範囲と小数の桁数を検証する | spec「UC記述が必須性の正本（明記された制約のみ）」 |
| M4 | 項目辞書にコード値・桁数・型の定義がない | リスクレベルは HIGH／MEDIUM／LOW・VARCHAR(20)。発生確率は NUMERIC(3,2)、影響度は NUMERIC(4,2)（小数 2 桁）。Java では BigDecimal で持ち、尺度を 2 桁にそろえる | spec「定義がなければ計画で決めて記録する」。前例は `RegisteredIssueUrgency`（英語コード）と `EvaluationCriterionItem` の重み（NUMERIC(5,2)、BigDecimal）。Double は 2 進数の誤差が出るため使わない |
| M5 | INF-PR-11 は対照表である | DB にマスタを作らず、enum `RiskLevel`（`label()` で 高・中・低）と CHECK 制約で表す | ADR-003。#1020 M5 と同じ |
| M6 | INF-PR-04 の状態遷移が UC の本文と合わない | 状態の列は持たない | UC に状態の記述がなく、項目辞書にも初期ステータスの定義がない |
| M7 | INF-PR-04 の単一性は「1 つのリスク」単位だが、UC にリスクを選ぶ手順がない | 要求項目ごとにリスク評価結果を 1 つだけ持つ（一意制約）。評価し直すと同じ行を更新する | UC の基本フロー、BUC-PR-02 アクティビティ6、SCR-010 と ER の PriorityScore.riskLevel |
| M8 | 記録者の名前が、INF は特定者・特定日時、EVT と BUC は評価者・評価日時 | 列名は evaluated_by・evaluated_at | BUC-PR-02 制約2、#1020 の命名 |
| M9 | EVT-PR-005 のフィールド名が requirementId | `backlogItemId` にし、Javadoc に「要求項目 = バックログアイテム」と書く | #1019 M7・#1020 M7 と同じ。EVT は正本ではない |
| M10 | #1019 M3 はリスクを priority_scores の列として加える予定だった | 別テーブル `risk_assessments` に持ち、priority_scores は変えない。#1019 M3 のリスクの予定はこの計画で置き換える | INF-PR-04 は独自の ID を持つ別の情報。priority_scores.value_score は NOT NULL のため、列を加えると価値の評価の前にリスクを評価できない |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | spi に集約 `RiskAssessment` と区分値 `RiskLevel`（HIGH「高」・MEDIUM「中」・LOW「低」）を置く | INF-PR-04・INF-PR-11、ADR-003 |
| D2 | `PUT /api/v1/backlog-items/{backlogItemId}/risk-assessment`。本文は `{"actorEmployeeId":"…","riskLevel":"HIGH","probability":0.30,"impact":7.5}`（probability と impact は任意）。初めての評価・評価し直しとも 200 を返す | 要求項目に 1 つの評価結果を冪等に設定する。#1019 D1・#1020 D2 と同じ方式 |
| D3 | PUT は本文全体の置き換えとする。評価し直しで発生確率・影響度を省略すると null にする | 要求ソースに指定がないため、PUT の置き換えの意味に合わせる |
| D4 | 判定の順は、リクエストの検証（400）→ 要求項目があるか（404）→ 所属チームの PO または開発者か（403）→ 保存 | 役割の判定に要求項目の所属チームが要る（#1019 D2・#1020 D3 と同じ） |
| D5 | ポート `PriorityDecisionRoleCheck` に `isProductOwnerOrDeveloperOfTeam` を加え、productDiscovery の `PriorityDecisionRoleCheckImpl` で `ProductTeamRoles.teamMatches` と `ProductTeamRoles.isDeveloper`（Tidy T2）を使って実装する。開発者は「メンバーに含まれ、PO でも SM でもない従業員」で、SM には許可しない。判定は `PriorityDecisionPermissions.requireProductOwnerOrDeveloperOfBacklogItemTeam`（操作名 "evaluate risk"）で行う | spec「ACT-02 と ACT-04 の両方が対象。既存の PriorityDecisionRoleCheck の枠組みを使う」。既存の開発者の定義（ReleasePlanningRoleCheckImpl）と同じ意味にする |
| D6 | `undecided_ag.risk_assessments`: id BIGINT PK、backlog_item_id BIGINT NOT NULL（UNIQUE `uk_risk_assessments_backlog_item`）、risk_level VARCHAR(20) NOT NULL（CHECK で 3 つのコード値）、probability NUMERIC(3,2)（CHECK 0〜1）、impact NUMERIC(4,2)（CHECK 1〜10）、evaluated_by BIGINT NOT NULL、evaluated_at TIMESTAMP NOT NULL、version BIGINT NOT NULL DEFAULT 0、created_at・updated_at TIMESTAMP NOT NULL。FK は張らない | M2〜M8・M10、楽観ロックの規約。要求項目は別モジュールのテーブル |
| D7 | 定数 `RISK_LEVEL_MAX_LENGTH`・`PROBABILITY_MIN`／`MAX`・`PROBABILITY_INTEGER_DIGITS`・`IMPACT_MIN`／`MAX`・`IMPACT_INTEGER_DIGITS`・`FRACTION_DIGITS` を `RiskAssessment` に置き、列定義・Bean Validation・テストはこれを参照する | ADR-002 |
| D8 | 範囲と桁数は、リクエスト（`@DecimalMin`・`@DecimalMax`・`@Digits`）とエンティティ（IllegalArgumentException）の両方で検証する。桁数を超える値は丸めずに拒否する | エンティティは API 以外から使われても不変条件を守る。既存の重みと同じ方式 |
| D9 | 同時の評価で起きる version の競合と一意制約違反を、サービスで `RiskAssessmentConflictException` に変換し、409・`w.ag.pr.2008`（「リスク評価はほかの操作で行われています」）にする。DB・ORM のメッセージは応答とログに含めない | 変換しないと評価基準の文言と ID（2003・2005）で返ってしまう。価値の評価（2006）・Kano 分類（2007）とも区別する |
| D10 | 同じ値で評価し直した場合も保存し、評価者・評価日時を更新して EVT-PR-005 を発行する | BUC-PR-02 制約2。#1020 D8 と同じ |
| D11 | EVT-PR-005 は spi の `RiskEvaluated(riskId, backlogItemId, riskLevel, evaluatedBy, evaluatedAt)` とし、受信側は作らない。イベントと応答は保存したエンティティから作る | UC が求めるのは発行だけ |
| D12 | `evaluate` と `reevaluate` の中で評価日時を `truncatedTo(ChronoUnit.MICROS)` し、作成日時・更新日時も切り捨てた値にする | spec の実装方針。PostgreSQL の timestamp はマイクロ秒までしか保持しない |
| D13 | 価値の評価や Kano 分類が先にあることを評価の条件にしない。RL-PR-04（レベルの自動判定）や優先順位の計算は作らない | UC の前置条件は要求項目の存在だけ。UC ではレベルを利用者が設定する（基本フロー4） |
| D14 | コマンドコントローラ `RiskAssessmentCommandController` に GET を置かない | 参照の UC はスコープ外。コマンド系とクエリ系を混在させない（spec） |

## API

- `PUT /api/v1/backlog-items/{backlogItemId}/risk-assessment`
- 200: 保存したリスク評価結果 `{id, backlogItemId, riskLevel, probability, impact, evaluatedBy, evaluatedAt}`（ID は文字列、riskLevel はコード値、probability・impact は小数 2 桁または null、evaluatedAt はマイクロ秒精度）
- 400（`w.ag.pr.2001`）: リスクレベルの省略・null（代替フロー4a）、3 つのコード値以外（制約1）、発生確率・影響度の範囲外・小数 3 桁以上・数値でない値、操作者の省略・空白、数値でない ID、読めない本文
- 403（`w.ag.pr.2002`）: 操作者が要求項目の所属チームの PO でも開発者でもない（SM、チーム外、別チームの PO、チームのプロダクトが論理削除済みの場合を含む）
- 404（`w.ag.pr.2004`）: 要求項目が存在しない（detail は「Backlog item not found: {id}」）
- 409（`w.ag.pr.2008`）: 同じ要求項目の評価と同時に保存して競合した
- エラー応答は RFC 9457（application/problem+json）で、スタックトレースを含めない

## 永続化

- `backend/src/main/resources/db/migration/ag/V20261226100000__add_risk_assessments_table.sql`（V20261225100000 の次。どの領域のフォルダにも同じ番号がないことを確かめた）
- エンティティ `RiskAssessment`（spi、`@Version`）、リポジトリ `RiskAssessmentRepository`（`findByBacklogItemId`、`saveAndFlush`）
- テストのプロファイルは Hibernate の create-drop でスキーマを作るため、スクリプトの内容は `RiskAssessmentMigrationTest` で検証した。あわせて、postgres:17.0 のコンテナに ag のスクリプトを順に流し、このスクリプトが適用できること、境界の値（0.00／1.00、1.00／10.00）と NULL を受け付け、要求項目の重複・未知のコード・1.01・0.99・10.01・リスクレベルの NULL を拒否することを確かめた

## Tidy First（振る舞いを変えない整理）

1. T1: `spi/PriorityScore.java` の Javadoc の「リスク…は UC-PR-006〜008 で加える」を、リスクはリスク評価結果（INF-PR-04）として別に持つ旨に直した（M10）
2. T2: `ReleasePlanningRoleCheckImpl` の private メソッド `isTeamDeveloper` を、`ProductTeamRoles` のパッケージプライベートな static メソッド `isDeveloper(ScrumTeam, SnowflakeId)` に移した。定義（メンバーに含まれ、PO でも SM でもない）は変えていない
3. T3: `PriorityDecisionPermissions` の要求項目の照会（404）を private メソッド `scrumTeamIdOf` に抽出した。あわせて `PriorityDecisionPermissionDeniedException` の Javadoc の一覧に Kano 分類（UC-PR-005）を加え、`PriorityDecisionBacklogItemQueryImpl` の Javadoc を UC-PR-004 に限らない書き方に直した

ワークフローの都合でテストを先に作成していたため、整理の後は `./gradlew :backend:compileJava` が通ることを確かめた。既存テストは、実装後に priorityDecision と RoleCheck の small テスト一式として通ることを確かめた。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の型（`RiskLevel`、`RiskAssessment`、`RiskEvaluated`、`EvaluateRiskCommand`、`EvaluateRiskCommandService`、`RiskAssessmentRepository`、`RiskAssessmentConflictException`、`RiskAssessmentCommandController`）とメソッド `isProductOwnerOrDeveloperOfTeam` の不足だけで失敗すること（Red、「シンボルを見つけられません」。javac の上限の 100 件）を確かめた
- small: `RiskLevelTest`（3 件）、`RiskAssessmentTest`（20 件）、`EvaluateRiskCommandServiceTest`（15 件）、`RiskAssessmentCommandControllerTest`（18 件）、`RiskAssessmentMigrationTest`（12 件）、`PriorityDecisionExceptionHandlerLoggingTest`（リスク評価の 8 件を追加）、`PriorityDecisionRoleCheckImplTest`（PO または開発者の判定の 7 件を追加）
- medium（Testcontainers）: `EvaluateRiskMediumTest`（16 件。PO と開発者の登録、確率・影響度の省略、EVT-PR-005 の受信、応答・イベント・DB の評価日時の一致、評価し直しで行が 1 つのまま、省略した値が null になること、3 つのレベル、priority_scores を書き換えないこと、400、評価済みの行が 400 で変わらないこと、403 の 4 種類、404）
- アサーションは AssertJ のみ
- 実装後（Green）の確認結果: 「確認結果」の節に記録する
- 誤実装を入れて、識別テストが意図した理由で失敗することを確かめた（ワークツリーの使い捨てのコピーで 1 つずつ入れ、確かめた後にコピーを削除した）
  - 権限の実装で PO だけを許可する: `PriorityDecisionRoleCheckImplTest` の開発者のテストが失敗した
  - 権限の実装でメンバーの SM も許可する: `PriorityDecisionRoleCheckImplTest` の SM のテストが失敗した
  - `PriorityDecisionPermissions` で PO だけの判定（`isProductOwnerOfTeam`）を流用する: `EvaluateRiskCommandServiceTest` の 14 件が失敗した
  - 評価し直しで、省略した確率・影響度に前回の値を残す: `RiskAssessmentTest` と `EvaluateRiskCommandServiceTest` の計 2 件が失敗した
  - 尺度を 2 桁にそろえない: `RiskAssessmentTest` の 2 件が失敗した
  - 小数の桁数の検証を外す: `RiskAssessmentTest` の 2 件が失敗した
  - `reevaluate` の切り捨てを外す: `RiskAssessmentTest` の 1 件が失敗した
  - 保存する前のエンティティからイベントを作る: `EvaluateRiskCommandServiceTest.shouldPublishFromSavedEntity` が失敗した
  - 競合を 2007 で記録する: `PriorityDecisionExceptionHandlerLoggingTest` の 1 件が失敗した
  - 要求項目の照会より先に役割を判定する: `EvaluateRiskCommandServiceTest` の 15 件が失敗した
  - `evaluate` で発生確率を検証しない: `RiskAssessmentTest` の 3 件が失敗した
  - 丸め方を `UNNECESSARY` から `HALF_UP` に変える: どのテストも失敗しなかった。桁数を超える値はその前の検証で拒否するため、この変更では振る舞いが変わらない
- この環境のシステム時計はマイクロ秒精度のため、medium テストだけでは切り捨ての有無を検出できない。切り捨ては small テスト（ナノ秒を含む日時・Clock）で検出する

## 確認結果

- `./gradlew :backend:test --tests 'undecided.agiloom.priorityDecision.*' --tests '...PriorityDecisionRoleCheckImplTest' --tests '...ReleasePlanningRoleCheckImplTest'`: 400 件、失敗 0
- `./gradlew :backend:mediumTest --tests 'undecided.agiloom.priorityDecision.*'`: EvaluateRisk 16・ClassifyKanoCategory 16・EvaluateValue 11・DefineEvaluationCriteria 17・UpdateEvaluationCriteria 15・ViewEvaluationCriteria 8 件、失敗 0
- `./gradlew :backend:sensorTest --rerun`（ArchitectureTest・ModulithTest）: 17 件、失敗 0、スキップ 1（既存の `@Disabled`）
- `./gradlew :backend:test --rerun`: 6119 件、失敗 0、スキップ 1

## スコープ外

- `UC-PR-006 Kano質問票を作成する.md` の機能（M1）
- リスク内容・備考・判断理由・状態（UC-PR-013・014 の範囲、M2・M6）
- 1 つの要求項目に複数のリスクを持つこと（M7）
- SCR-010 の画面
- リスク評価結果の参照 API と EVT-PR-005 の受信側（D11）
- priority_scores へのリスクの反映、RL-PR-04、優先順位の計算（M10・D13、UC-PR-008 などの範囲）
- api-gateway のルーティング（既存の priorityDecision の API にもない）
