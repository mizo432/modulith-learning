# Issue #1017 UC-PR-002 評価基準を更新する 実装計画

## 対象

- UC-PR-002「評価基準を更新する」（RDRA: AG-03 優先順位決定、BUC-PR-01 優先順位評価基準の定義）
- 関連アクター: ACT-02（プロダクトオーナー）。EVT-PR-002 の権限要件も「プロダクトオーナーのみ」
- 前置条件: 評価基準が既に定義されていること
- 基本フロー: 3. 評価項目や重み付けを修正する → 5. 評価基準（INF-PR-01）を更新する
- 代替フロー 3a: 重みの合計が 100% でなければエラー
- 後置条件: EVT-PR-002「評価基準が更新された」が発行される（基本フロー5の完了後）
- 制約1: 重みの合計は 100%。制約2: 変更履歴の記録（変更理由・日時を記録する）

## 前提

- 仕様: `spec1017-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-03 優先順位決定/03.システム境界/01.ユースケース/UC-PR-002 評価基準を更新する.md`
- BUC-PR-01（制約2 変更履歴の記録、制約3 価値・Kano・リスク・コストを少なくとも含む）、INF-PR-01（状態遷移「更新中: 定義済み → 定義済み」）、EVT-PR-002（正本ではない）
- #1016 の計画（`docs/plans/issue-1016-plan.md`）の決定 D1〜D12 を引き継ぐ
- 手本: releaseManagement の UC-AD-020 改善アクションの更新（#793）

## RDRA の矛盾の解決

| # | 矛盾 | 解決 | 根拠 |
|---|------|------|------|
| M1 | spec1017-task.md の「UC定義」は `UC-PR-002 優先順位を更新する.md` を指すが、同じディレクトリに `UC-PR-002 評価基準を更新する.md` がある | 正本を `UC-PR-002 評価基準を更新する.md` にする。`優先順位を更新する.md`（SCR-012、優先度 1〜10）は別の機能で対象外 | Issue #1017 のタイトル、ユースケース一覧、BUC-PR-01 の関連 UC、EVT-PR-002 の関連 UC がすべて「評価基準を更新する」を指す（#1016 M1 と同じ解決） |
| M2 | BUC-PR-01 と INF-PR-01 に状態「更新中」がある | 状態は DEFINED のままにし、「更新中」は保存しない（status 列の CHECK も変えない） | INF-PR-01 の遷移先は定義済みで、ステート一覧に「更新中」はない |
| M3 | EVT-PR-002 では reason が任意、UC 制約2 は変更理由の記録を求める | 変更理由を必須にする | 必須性の正本は UC 記述（spec の優先順位3）。EVT は正本ではない |
| M4 | 変更理由の最大文字数がどこにも定義されていない | `EvaluationCriteria.CHANGE_REASON_MAX_LENGTH = 1000`（備考と同じ桁数） | ADR-002。#1016 D2 の決め方に合わせた |
| M5 | spec は「終端状態は完全不変とし、更新系は 409」とする | 評価基準には終端状態がない（状態は DEFINED だけ）ため適用しない | `EvaluationCriteriaStatus` |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | 評価項目はカテゴリと項目名の組で既存の項目と突き合わせる。同じ組は既存の項目（同じ ID）の重みと表示順を書き換え、新しい組は追加し、入力にない組は orphanRemoval で削除する | Hibernate は flush のとき INSERT を DELETE より先に実行する。全件を入れ替えると、同じ組を残す更新が一意制約 `uk_evaluation_criterion_items_category_name` に違反する（medium テストで確認した） |
| D2 | 評価項目の `weight`・`display_order` 列の `updatable = false` を外す。DDL は変えない | D1 で既存の項目の重みと表示順を書き換えるため |
| D3 | 更新でも定義と同じ規則（必須カテゴリ・組の一意性・重みの合計、各項目の重みの範囲と桁数・項目名）を、評価項目を書き換える前に検証する | 規則に反した場合に集約・DB・イベントを変えない（代替フロー3a） |
| D4 | 判定の順は 権限（403）→ 評価基準があること（404）→ 入力の規則（400） | 権限のない操作者に評価基準の有無を明かさない（#1016 D8） |
| D5 | 同時の更新はサーバー側の version 列（楽観ロック）で検出する。本文に version は持たない。`OptimisticLockingFailureException` は包まずに伝え、例外ハンドラが 409（`w.ag.pr.2005`）にする。同時の更新が同じ新しい評価項目（組）を加えた場合は、評価項目の INSERT が評価基準の version 付き UPDATE より先に実行されるため、一意制約 `uk_evaluation_criterion_items_category_name` の違反（`DataIntegrityViolationException`）になる。サービスがこれを `OptimisticLockingFailureException` に変換し、同じ 409（2005）にする | #778・#784・#793 と同じ形。`IllegalStateException` に包む、または一意制約違反をそのまま伝えると、既存のハンドラが「定義済み（2003）」として記録してしまう。定義（POST）の一意制約違反は従来どおり 2003 |
| D6 | 変更理由と更新日時は EVT-PR-002（`EvaluationCriteriaUpdated`: criteriaId・productId・updatedBy・updatedAt・reason）に持たせ、集約の `updated_at` も更新する。EVT-PR-002 を受ける `@ApplicationModuleListener`（`EvaluationCriteriaChangeHistoryListener`。受信時はメッセージID `i.ag.pr.1001` の INFO を出す）を置き、更新のたびに EVT-PR-002 をイベント発行ログ（event_publication）へ保存する。変更履歴のテーブルは作らない | AGENTS.md「状態遷移の履歴はロングタームイベントパターンで担保し、専用の監査ログは持たない」。spec「Flyway は原則不要」。Spring Modulith はトランザクションに結び付いたリスナーがあるイベントだけを発行ログに保存するため、リスナーがないと記録が残らない（medium テストで、リスナーがないと 0 件、あると更新ごとに 1 件になることを確かめた）。完了の扱いは既定の UPDATE（完了日時を設定して行を残す）で、削除の設定・呼び出しはない |
| D7 | 値が変わらない更新でも保存し、イベントを発行する | 変更理由と日時の記録を残すため（#793 と同じ扱い） |
| D8 | 備考は更新しない（本文に含まれていても無視する） | UC 基本フロー3 で修正するのは評価項目と重みだけ |
| D9 | 変更理由はリクエスト（`@NotBlank`・`@Size`）とサービスの両方で検証する | リクエストの検証を経ない呼び出しでも記録の欠落を防ぐ |
| D10 | 業務エラーのメッセージ ID に `w.ag.pr.2004`（対象なし 404）・`w.ag.pr.2005`（同時更新 409）を加え、2001・2002 の文言を定義と更新の両方に当てはまる表現にした（ID は変えない） | spec「業務エラーはメッセージID付きで WARN」 |

## API

- `PUT /api/v1/products/{productId}/evaluation-criteria`
- 本文: `{"actorEmployeeId": "…", "reason": "…", "items": [{"category": "VALUE", "name": "…", "weight": 40}, …]}`
- 200: 定義（POST）と同じ形の評価基準（ID は文字列、`updatedAt` は更新日時）
- 400: 変更理由の未入力・空白・最大文字数超過、評価項目の入力不正（定義と同じ）、必須カテゴリの不足、合計が 100 でない、組の重複、数値でない ID、読めない本文
- 403: 操作者がプロダクトの PO でない（存在しない・論理削除済みのプロダクトを含む）
- 404: プロダクトに評価基準が定義されていない
- 409: 同時の更新と競合した
- エラー応答は RFC 9457（application/problem+json）で、スタックトレースを含めない

## 永続化

- マイグレーションは追加しない（必要な列は #1016 の `V20261223100000__add_evaluation_criteria_tables.sql` にすべてある）

## Tidy First（振る舞いを変えない整理）

1. T1: `EvaluationCriteria.define` の 3 つの検証を private の `validateItems` にまとめた
2. T2: `PriorityDecisionRoleCheck.isProductOwner`・`PriorityDecisionPermissions.requireProductOwner`・`PriorityDecisionPermissionDeniedException` の Javadoc に、評価基準の更新（UC-PR-002、EVT-PR-002 の権限要件）も対象だと書き加えた
3. T3: 評価項目の入力型をトップレベルに出した（`DefineEvaluationCriteriaCommand.Item` → `EvaluationCriterionItemInput`、`DefineEvaluationCriteriaRequest.Item` → `EvaluationCriterionItemRequest`）。既存テストの参照も移した

整理の間は新しいテストを作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.agiloom.priorityDecision.*' --tests 'undecided.ModulithTest' --tests 'undecided.ArchitectureTest*'` が通ること（104 件、失敗 0、スキップ 1）を確かめてから、新しいテストを戻した。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の型・メソッド（`EvaluationCriteriaUpdated`、`UpdateEvaluationCriteriaCommandService`、`EvaluationCriteria.update` など）の不足だけで失敗すること（Red、58 件）を確かめた
- small: `EvaluationCriteriaTest`（Update）、`UpdateEvaluationCriteriaCommandServiceTest`、`UpdateEvaluationCriteriaControllerTest`、`PriorityDecisionExceptionHandlerLoggingTest`（404・409 の分岐を追加）、`EvaluationCriteriaChangeHistoryListenerTest`
- medium（Testcontainers）: `UpdateEvaluationCriteriaMediumTest`
- 誤実装を入れて、識別テストが意図した理由で失敗することを確かめた（確かめた後に元へ戻した）
  - 全件の入れ替え（組で突き合わせない）: medium の 5 件が一意制約違反（409）で失敗し、small の ID を保つテストも失敗した
  - `weight` を `updatable = false` のままにする: medium の 3 件が DB の重みが古いままで失敗した
- アサーションは AssertJ のみ

## スコープ外

- `UC-PR-002 優先順位を更新する.md` の機能（M1）
- SCR-010 の画面と更新完了メッセージ（バックエンドのみ）
- 状態「更新中」の永続化（M2）
- 他モジュールで EVT-PR-002 を受信する側（購読する UC が定義されていない。D6 のリスナーはモジュール内で変更履歴を残すためのもの）
- 変更履歴の参照
- EVT-PR-001 のイベント発行ログへの保存（UC-PR-001 に変更理由を記録する要求がない）
