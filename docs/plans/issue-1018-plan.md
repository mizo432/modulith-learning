# Issue #1018 UC-PR-003 評価基準を参照する 実装計画

## 対象

- UC-PR-003「評価基準を参照する」（RDRA: AG-03 優先順位決定、BUC-PR-01 優先順位評価基準の定義）
- 関連アクター: ACT-01（従業員）・ACT-02（プロダクトオーナー）・ACT-05（トラッキング担当）
- 前置条件: ログインしていること、評価基準が定義されていること
- 基本フロー: SCR-010 で「評価基準を参照」を選ぶ → 3. 評価基準（INF-PR-01）を表示する
- 代替フロー 3a: 評価基準が未定義なら「評価基準が未定義です」と表示し、PO に定義を促す
- 関連イベント: なし
- 制約1: 全ユーザーが参照できる

## 前提

- 仕様: `spec1018-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-03 優先順位決定/03.システム境界/01.ユースケース/UC-PR-003 評価基準を参照する.md`
- BUC-PR-01（アクティビティ3「評価基準の確認」の担当は ACT-01・02・05、制約1「評価基準は全関係者が参照できる状態で管理する」）、INF-PR-01（評価基準ID、評価項目名、重み付け、定義者、定義日時、更新日時、備考）
- #1016・#1017 の計画（`docs/plans/issue-1016-plan.md` D1〜D12、`docs/plans/issue-1017-plan.md` D1〜D10）を引き継ぐ
- 手本: releaseManagement の UC-AD-021 改善アクションを参照する（#794、`docs/plans/issue-794-plan.md` V1〜V5）
- 項目辞書・物理データモデルには評価基準の定義がない（#1016 M5）。今回は列も項目長も追加しないため影響しない

## RDRA の矛盾の解決

| # | 矛盾 | 解決 | 根拠 |
|---|------|------|------|
| N1 | spec1018-task.md の「UC定義」は `UC-PR-003 優先順位を参照する.md` を指すが、同じディレクトリに `UC-PR-003 評価基準を参照する.md` がある | 正本を `UC-PR-003 評価基準を参照する.md` にする。`優先順位を参照する.md`（SCR-012、ACT-02・05、優先順位の一覧と変更履歴）は別の機能で対象外 | Issue #1018 のタイトル、spec の見出し、ユースケース一覧（9 行目）、BUC-PR-01 の関連 UC、spec のアクター（ACT-01・02・05）がすべて「評価基準を参照する」と一致する（#1016 M1・#1017 M1 と同じ解決） |
| N2 | spec は「ACT-01・ACT-02・ACT-05 が参照できる。既存の PriorityDecisionRoleCheck の枠組みを使う」とするが、`PriorityDecisionRoleCheck` で判定できるのは PO だけ | 参照ではプロダクトでの役割を求めない。理由を `PriorityDecisionPermissions` のクラス Javadoc に書く。何もしない判定メソッドや操作者 ID のパラメータは追加しない | UC 制約1「全ユーザーが参照できる」（必須性の正本は UC、spec の優先順位3）と BUC-PR-01 制約1。PO で判定すると ACT-01・ACT-05 を拒否してしまう。#794 V2・`ReleasePlanningPermissions` と同じ扱い |
| N3 | 代替フロー 3a は「評価基準が未定義です」の表示と PO への案内 | API は 404（RFC 9457）を返し、既存のメッセージID `w.ag.pr.2004`（「評価基準が定義されていません」）で WARN を出す。画面の文言と案内は対象外 | spec「対象がなければ 404」。画面は作らない（N4） |
| N4 | 基本フローの画面操作（SCR-010） | 画面は作らず API だけを作る | 画面仕様は正本ではない（spec の優先順位4）。#1016・#1017 もバックエンドのみ |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| V1 | `GET /api/v1/products/{productId}/evaluation-criteria` で 1 件を返す。一覧 API や `/evaluation-criteria/{id}` は作らない | 評価基準はプロダクトごとに 1 つ（#1016 D1、一意制約）。定義・更新と同じリソースのアドレスにする。基本フローはプロダクトの画面（SCR-010）から始まる |
| V2 | コマンド用の `EvaluationCriteriaCommandController` とは別に、クエリ用の `EvaluationCriteriaQueryController`（パッケージプライベート、GET のみ）を置く | spec「コントローラはコマンド系とクエリ系を混在させない」、`ArchitectureTest` の CQRS 規則 |
| V3 | `EvaluationCriteriaQueryService.getByProductId` を追加する。依存はリポジトリだけで、`PriorityDecisionRoleCheck`・イベント発行者・時計を持たない。`@Transactional(readOnly = true)` を維持する | N2。UC に関連イベントがなく、参照で状態を変えない |
| V4 | 評価基準がなければ `EntityNotFoundException("Evaluation criteria not found: product {id}")` とし、更新 API と同じ文言・同じ 404（`w.ag.pr.2004`）にする。存在しないプロダクトも評価基準がないため 404 | 同じ事実を同じ表現で返す（Tidy T1 で生成を共通化） |
| V5 | 応答は定義・更新と同じ `EvaluationCriteriaResponse` を使い、形を変えない（version は加えない） | INF-PR-01 の属性はすべて揃っている。形を変えると POST・PUT の既存契約も変わる |
| V6 | `PriorityDecisionExceptionHandler` の `assignableTypes` に `EvaluationCriteriaQueryController` を加える | 数値でない ID（400、`w.ag.pr.2001`）と 404 を RFC 9457 にし、メッセージID付きの WARN を出すため |

## API

- `GET /api/v1/products/{productId}/evaluation-criteria`（操作者は受け取らない）
- 200: 定義（POST）・更新（PUT）と同じ形の評価基準（id・productId・createdBy は文字列、status、remarks、items は入力の順で category・name・weight、createdAt、updatedAt）
- 400: プロダクト ID が数値でない
- 404: プロダクトに評価基準が定義されていない（存在しないプロダクトを含む）
- エラー応答は RFC 9457（application/problem+json）で、スタックトレースを含めない

## 永続化

- マイグレーションは追加しない（テーブルは #1016 で作成済み、spec「Flyway は不要」）

## Tidy First（振る舞いを変えない整理）

1. T1: `UpdateEvaluationCriteriaCommandService` の 404 の例外の生成を、パッケージプライベートの `NotFoundExceptions.evaluationCriteriaOf(SnowflakeId)` に抽出した（releaseManagement の `NotFoundExceptions` に倣った）。文言は変えていない
2. T2: `EvaluationCriteriaResponse` と `EvaluationCriteriaRepository.findByProductId` の Javadoc に、参照（UC-PR-003）でも使うことを書き加えた
3. T3: `PriorityDecisionPermissions` のクラス Javadoc に、参照は役割を求めないことと理由（N2）を書いた。`PriorityDecisionExceptionHandler` の 404 のハンドラとメッセージID の Javadoc も参照を含む表現にした

ワークフローの都合でテストを先に作成していたため、整理の後は `./gradlew :backend:compileJava` が通ることを確かめた。既存テストは、テストのコンパイルが新しいテスト（Red）で失敗するため、実装後に priorityDecision の small テスト一式として通ることを確かめた（振る舞いを変えていないことは、PUT の 404 の文言を確かめる既存テストが通ることで確認した）。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の型・メソッド（`EvaluationCriteriaQueryController` 2 件、`EvaluationCriteriaQueryService.getByProductId(SnowflakeId)` 8 件）の不足だけで失敗すること（Red、10 件）を確かめた
- small: `EvaluationCriteriaQueryServiceTest`（3 件）、`EvaluationCriteriaQueryControllerTest`（4 件）、`PriorityDecisionExceptionHandlerLoggingTest`（GET の 404・400・成功の 3 件を追加）
- medium（Testcontainers）: `ViewEvaluationCriteriaMediumTest`（8 件。定義後・更新後の参照、別プロダクトとの区別、PO のいないプロダクト、参照で行・イベント・event_publication が変わらないこと、404 の 2 種類、400）
- アサーションは AssertJ のみ
- 実装後（Green）の確認結果
  - `./gradlew :backend:test --tests 'undecided.agiloom.priorityDecision.*'`: 140 件、失敗 0
  - `./gradlew :backend:mediumTest --tests undecided.agiloom.priorityDecision.internal.ViewEvaluationCriteriaMediumTest --tests …UpdateEvaluationCriteriaMediumTest --tests …DefineEvaluationCriteriaMediumTest`: 8・15・17 件、失敗 0
  - `./gradlew :backend:sensorTest`（ArchitectureTest・ModulithTest）: 17 件、失敗 0、スキップ 1
  - `./gradlew :backend:test --rerun`: 5915 件、失敗 0、スキップ 1
  - mediumTest は `forkEvery = 1` のため、`--tests` は完全修飾名で指定する。先頭が `*` のパターンでは全テストクラスごとに JVM が起動し、20 分を超えても終わらなかった
- 誤実装を入れて、識別テストが意図した理由で失敗することを確かめた（確かめた後に元へ戻した）
  - `assignableTypes` から `EvaluationCriteriaQueryController` を外す: `EvaluationCriteriaQueryControllerTest` の 400・404 と、`PriorityDecisionExceptionHandlerLoggingTest` の参照の 400・404 の計 4 件が失敗した
  - `getByProductId` で `save` を呼ぶ: `EvaluationCriteriaQueryServiceTest.shouldReturnCriteriaOfProduct`（`verifyNoMoreInteractions`）が失敗した

## スコープ外

- `UC-PR-003 優先順位を参照する.md` の機能（N1）
- SCR-010 の画面、「評価基準が未定義です」の表示と PO への案内（N3・N4）
- 変更履歴（EVT-PR-002）の参照（UC-PR-003 の後置条件は INF-PR-01 の表示だけ）
- api-gateway のルーティング（既存の評価基準 API にもない）
