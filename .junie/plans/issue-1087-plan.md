# Issue #1087 UC-SR-006 インクリメントをデモする 実装計画

## Tidy First（振る舞いを変えない整理、3回）

各回の後に、既存の outcomeAdaptation の small テストを変更なしで実行する。#1086（`modulith-learning-1086`）と同じ内容の整理は同じ形にして、後のマージで衝突しないようにする。

1. `SprintReview`: `requireAgendaSettable` と `requireParticipantsRegistrable` で重複している状態の判定を `private boolean isPreparingOrPrepared()` に抽出し、余分な空行を削除する（#1086 と同じ）
2. `SprintReviewResponse`: `idString` を package-private にして Javadoc を付け、ファイル末尾の `}}` を整形する（#1086 と同じ）
3. `SprintReviewCommandSupport`: `PrepareSprintReviewCommandService` にあるチームメンバーの判定を `requireTeamMember(scrumTeamRoleCheck, scrumTeamId, actorEmployeeId, operation)` に抽出する。例外のメッセージは一字も変えない

## 対象

- UC-SR-006「インクリメントをデモする」（RDRA: AG-06 成果適応の UC-SR 系、BUC-LR-01、ACT-04 開発者）
- 実施中の Sprint Review で、準備済みのデモ対象インクリメント（INF-SR-04）を1件選び、説明・実施結果（失敗した場合は失敗の理由）を記録して、EVT-SR-006「インクリメントがデモされた」を発行する
- 代替フロー 2a（複数のインクリメント）: デモ対象ごとに API を呼んで順に記録する
- 代替フロー 4a（デモ失敗）: 成否を FAILED にして失敗の理由を記録する
- 制約1: DoD を満たしていない作業はデモ対象にできない。制約2: 説明と実施結果を記録できる

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-006 インクリメントをデモする.md`
- #1082（開始）・#1083（準備）・#1085（議題設定）の `SprintReview` 集約、`sprint_review_demo_targets` テーブル、API を土台にする
- AG-06 は SR 系（成果適応）の定義に従う

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → UC 本文。EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| 1 | 記録できる状態 | 開催中（IN_PROGRESS）だけ。それ以外は 409 | UC 前置条件「Sprint Reviewが実施中であること」。INF-SR-11 / `SprintReviewStatus` で IN_PROGRESS は「開催中」 |
| 2 | 準備完了→開催中の遷移 | 本 Issue では実装しない | 遷移の担当がステートマシン図（TR-SR-03）では UC-SR-001、INF-SR-01 の状態遷移表では UC-SR-005 で、資料間で一致しない。どちらも本 Issue の対象外。#1086 も実装していない |
| 3 | 保存先 | 既存の `sprint_review_demo_targets`（INF-SR-04）に列を追加して更新する | INF-SR-04 の同一性（SprintReviewID＋インクリメント名）と UC 複合図の操作種類「更新」 |
| 4 | 説明・実施結果の長さ | `TEXT`。アプリで上限を設けない | 項目辞書の「説明」「結果」は TEXT 無制限。EVT-SR-006 の最大500・1000、SR-03 画面の最大2000は採らない |
| 5 | 失敗情報 | 区分 `demo_outcome VARCHAR(20)`（SUCCEEDED・FAILED）と、失敗の理由 `failure_reason TEXT` を追加。FAILED なら理由は必須、SUCCEEDED なら理由は指定不可（400） | 代替フロー4a の「失敗情報」を区別するには区分が必要。分岐は区分で行う（ADR-003）。定数 `SprintReviewDemoTarget.DEMO_OUTCOME_MAX_LENGTH = 20`（ADR-002） |
| 6 | 実施日時 | `demonstrated_at TIMESTAMP` を追加し、Clock の時刻を記録する | EVT-SR-006 の必須属性「実施日時」。デモ済みかどうかも区別できる |
| 7 | 権限 | 対象 Sprint のチームの開発者（メンバーに含まれ、PO でも SM でもない人）以外は 403 | UC の関連アクターは ACT-04 だけ。#1084・#1085 も関連アクターをそのまま権限にした。SR-03 画面の編集権限は正本にしない |
| 8 | DoD | 記録時点で、選んだデモ対象の Sprint Backlog 項目が完了（DONE）でない、または Sprint Backlog にない（論理削除済み）なら 400 | 制約1。準備の後に完了でなくなった項目を防ぐ。`ReviewSprintBacklogQuery` を使う |
| 9 | EVT-SR-006 の属性 | `IncrementDemonstrated(demoTargetId, sprintReviewId, sprintId, incrementName, outcome, result, failureReason, demonstratedBy, demonstratedAt)` | イベント属性一覧の demoId・sprintReviewId・デモ対象・実施結果・実施日時に、既存イベントと同じく sprintId と操作者、失敗情報を加えた |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `POST /api/v1/sprints/{sprintId}/sprint-review/demo-targets/{demoTargetId}/demonstration`。200 と `SprintReviewResponse` を返し、`demoTargets[]` に `outcome`・`result`・`failureReason`・`demonstratedAt` を追加する | 既存のコマンド API と同じく sprintId を起点にする。完了の表示（基本フロー7）は 200 の応答で表す |
| 再記録 | 同じデモ対象への再記録は上書きし、イベントは毎回発行する。成功で再記録すると前回の失敗の理由は残さない | 操作種類は「更新」。失敗後の再デモは自然で、UC に禁止の記述はない |
| 説明の省略 | 説明が null なら準備時の説明を残し、値があれば置き換える | 省略しただけで準備時の説明が消えるのを防ぐ |
| 判定順 | Review の存在（404）→ Sprint の存在（404）→ チームの存在（404）→ 開発者（403）→ 状態（409）→ デモ対象の存在（404）→ DoD（400）→ 成否と失敗の理由の照合（400）→ 保存 → イベント発行 | 既存サービスの順序に合わせる。権限のない人に状態を明かさない |
| 照合の置き場所 | 状態と、成否と失敗の理由の相関は `SprintReview#demonstrate` で、値を変更する前に照合する。`SprintReviewDemoTarget#recordDemo` は package-private | 集約の不変条件として、どの呼び出し元からも守られる |
| 楽観ロック | 記録のたびに集約ルートの `updatedAt` を更新し、version を進める | 子エンティティの値だけを変えても親の version は進まない。同時の記録は既存のハンドラで 409 になる |

## 実装内容

- DDL: `backend/src/main/resources/db/migration/ag/V20261211140000__add_sprint_review_demo_results.sql`
- outcomeAdaptation.spi: `SprintReview`（`requireDemonstrable`・`findDemoTarget`・`demonstrate`、Tidy First）、`SprintReviewDemoTarget`（列・定数・`recordDemo`）、`DemoOutcome`、`IncrementDemonstrated`
- outcomeAdaptation.internal: `DemonstrateIncrementCommand`、`DemonstrateIncrementCommandService`、`DemonstrateIncrementRequest`、`SprintReviewCommandController`、`SprintReviewResponse`（Tidy First と項目の追加）、`SprintReviewCommandSupport`・`PrepareSprintReviewCommandService`（Tidy First）、`SprintReviewExceptionHandler`・`SprintReviewPermissionDeniedException`（Javadoc のみ）
- 対象モジュール外の変更: なし（既存のポート `ReviewTargetSprintQuery`・`ReviewScrumTeamQuery`・`ReviewSprintBacklogQuery` で足りる）

## テスト

- small: `DemoOutcomeTest`、`SprintReviewDemonstrationTest`、`DemonstrateIncrementCommandServiceTest`、`SprintReviewCommandControllerTest`（UC-SR-006 の節を追加）
- medium: `DemonstrateIncrementMediumTest`（開催中への遷移は範囲外のため、JdbcTemplate で状態を IN_PROGRESS にしてから検証する）

## 実行結果

- Tidy First の各回の後: `./gradlew :backend:test --tests 'undecided.agiloom.outcomeAdaptation.*'` で既存の 213 件がすべて成功（3回とも）
- Red: 新しいテストを戻した直後の `./gradlew :backend:compileTestJava` は、未実装の型・メソッドによるコンパイルエラーで失敗
- Green（small、outcomeAdaptation）: 282 件すべて成功（新規 69 件を含む）
- medium（outcomeAdaptation）: `./gradlew :backend:mediumTest --tests 'undecided.agiloom.outcomeAdaptation.*'` で 42 件すべて成功（新規 9 件を含む）
- small 全件: `./gradlew :backend:test` で 3969 件中、失敗 0・スキップ 1（既存の `@Disabled` の `ModulithTest#createModulithsDocumentation`）。`ModulithTest#verifyPackageConformity`（`ApplicationModules.verify()`）は成功
- Migration: test プロファイルは `ddl-auto: create-drop` で Flyway を使わないため、postgres:17.0 のコンテナに ag の `V20261210140000`・`V20261210160000`・`V20261211140000` を順に適用して成功を確認した。CHECK 制約が定義にない成否を拒否することも確認した

## 未対応・確認事項

- 開催中（IN_PROGRESS）へ遷移させる API がまだない。本 Issue の API は前置条件どおり開催中のときだけ記録できるため、遷移が実装されるまで実際の利用では到達できない。遷移をどの Issue で実装するかはユーザーの判断が必要
- 画面 SR-03 は対象外（#1082〜#1086 と同じくバックエンドだけ）
