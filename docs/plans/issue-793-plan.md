# Issue #793 UC-AD-020 改善アクションを更新する 実装計画

## 対象

- UC-AD-020「改善アクションを更新する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-08 レトロスペクティブの管理）
- 説明: #792（UC-AD-019）で記録した改善アクションの進捗・状態を修正する
- 関連アクター: ACT-03（スクラムマスター）・ACT-04（開発者）。BUC-AD-08 制約2 により、改善アクションを記録・更新できるのは SM と開発者だけ
- 前置条件: 改善アクション（INF-AD-09）が既に存在すること
- 基本フロー: 4. 進捗、状態を修正する → 6. 改善アクション（INF-AD-09）を更新する
- 代替フロー 4a: 必須項目が未入力の場合はエラーにする
- 後置条件: 改善アクション（INF-AD-09）が更新され、EVT-AD-013「改善アクションが更新された」が発行される
- 制約1: 進捗は必須入力。制約2: 状態は定義された状態遷移ルールに従う

## 前提

- 仕様: `spec793-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-020 改善アクションを更新する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-08 レトロスペクティブの管理.md`
- 情報: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-09 改善アクション_情報属性一覧.md`
- イベント: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.イベント/EVT-AD-013 改善アクションが更新された_イベント属性一覧.md`（正本ではない）
- 項目辞書（`2_RDRASpec/項目辞書.md`）と物理データモデル（`2_RDRASpec/物理データモデル.md`）に改善アクションの定義はない（#792 と同じ）
- テーブル `undecided_ag.improvement_actions` は #792 のマイグレーション（`V20261221100000__add_improvement_actions_table.sql`）にある
- #792 の決定（R1〜R11）を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. T1: `ImprovementActionQueryService` の Javadoc の「記録のコマンド API が保存した」を、「改善アクションのコマンド API が保存した」にした
2. T2: `ImprovementActionRepository` の Javadoc の「同時の記録による一意制約違反」を、記録の一意制約違反と更新の楽観ロックの失敗の両方を挙げる書き方にした
3. T3: `ReleasePlanningPermissions.requireScrumMasterOrDeveloper` と `ReleasePlanningRoleCheck.isScrumMasterOrDeveloper` の Javadoc の対象に、改善アクションの更新（UC-AD-020）を加えた

いずれも Javadoc だけの変更。整理の間は新しいテストを作業ツリーの外へ退避し、`ImprovementActionCommandControllerTest` を HEAD の内容に戻した。整理を 1 つ行うたびに、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が終了コード 0 になることを確かめた。最後に新しいテストを戻し、退避前と同じ内容であることを `cmp` で確かめた。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型・メソッドがないことだけを理由に失敗する（Red。エラー 63 件、すべて「シンボルを見つけられません」または未定義のメソッド参照）ことを確かめた。足りなかったのは次のとおり
  - `ImprovementAction.update`、`ImprovementAction.getProgress`、`ImprovementAction.PROGRESS_MAX_LENGTH`
  - `ImprovementActionStatus.isTerminal`、`ImprovementActionStatus.canTransitionTo`
  - `ImprovementActionUpdated`、`UpdateImprovementActionCommand`、`UpdateImprovementActionCommandService`
  - `ImprovementActionRepository.findByIdAndRetrospectiveId`
- 実装後の結果は「テスト結果」に書く

## RDRA 資料間の食い違いと解決

spec793-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性・制約の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| P1 | UC は「進捗」と「状態」を修正すると書き、進捗を必須とする（制約1）が、INF-AD-09 には「進捗」の属性がない | 進捗を状態とは別の自由記述の項目 `progress` として持ち、`improvement_actions` に NULL を許す列を追加する。記録（UC-AD-019）では入力しないため、記録時は null | 必須性の正本は UC 本文（優先順位 3）。UC は進捗と状態を別の項目として並べる。別 BUC の UC-LR-006 にも自由記述の「進捗メモ」がある。状態と同じものとみなすと、制約1 が状態の必須の繰り返しになる。内容（content）で上書きすると、記録した改善内容（#792 R1）が失われる |
| P2 | 進捗の最大文字数 | 2000 文字（`ImprovementAction.PROGRESS_MAX_LENGTH`） | 項目辞書・INF・UC に定めがない。#792 の R2・R5 と同じく、EVT-AD-013 の「更新内容」（2000 文字）に合わせた |
| P3 | 状態遷移ルール（制約2） | INF-AD-09 の状態遷移表のとおり、未着手→実行中→完了→効果確認中の隣への前進だけを許す。飛び越し・後戻りは 409。効果確認中は終端状態で、どの更新も 409。終端状態でなければ、同じ状態のままの更新（進捗だけの修正）を許す | 状態遷移表の各遷移のトリガーは UC-AD-020 で、効果確認中の遷移先は「-」。spec「終端状態の更新は 409」。同じ状態を許すことは要求ソースに明示がない設計判断で、許さないと状態を進めずに進捗を修正できないため |
| P4 | アクション名・内容・担当者・期限を更新するか | 更新しない。本文に含まれていても無視する | UC 基本フロー4 の修正対象は進捗と状態だけ（#784 U4 と同じ扱い） |
| P5 | EVT-AD-013 の「更新内容」と「更新者」 | 更新内容は更新後の進捗として持ち、状態（更新後）も持つ。更新者は従業員の Snowflake ID で持つ。受信側がレトロスペクティブを特定できるよう、レトロスペクティブの ID も持つ | EVT 属性一覧は正本ではない。#784 U5 と #792 の先例に合わせた |
| P6 | 更新者を INF-AD-09 に保存するか | 保存しない（イベントにだけ持つ） | INF-AD-09 に更新者の属性はない（#784 U6 と同じ） |
| P7 | 画面 SCR-026 と基本フロー1〜3・7 | 作らない。API だけを作る | spec が frontend の変更を禁じている |

## 設計判断

- API は `PUT /api/v1/retrospectives/{retrospectiveId}/improvement-actions/{improvementActionId}` とし、200 で更新後の改善アクションを返す。本文は `{actorEmployeeId, progress, status}`。状態はコード値で受け取る（ADR-003）
- 更新は既存の `ImprovementActionCommandController` に加えた（spec の指定）。例外ハンドラーの `assignableTypes` にこのコントローラーがすでに入っているため、エラーは RFC 9457 で返る
- 処理の順序は 入力の検証（400）→ レトロスペクティブの存在（404）→ スプリントの存在（404、論理削除済みを含む）→ SM または開発者の判定（403）→ レトロスペクティブに属する改善アクションの存在（404）→ 終端状態・状態遷移（409）→ 進捗の検証（400）→ `saveAndFlush`（楽観ロックの失敗は 409）→ EVT-AD-013 の発行。権限のない操作者に改善アクションの有無を明かさない。プロダクトは記録と同じく、レトロスペクティブ → スプリント（spi のポート `RetrospectiveTargetSprintQuery`）の順に辿る
- 改善アクションは `findByIdAndRetrospectiveId` で取得し、別のレトロスペクティブに属する改善アクションは存在しないものとして 404 にする
- 状態遷移は `ImprovementActionStatus.isTerminal` と `canTransitionTo` で判定する（`HypothesisStatus` と同じ形、ADR-003）
- `ImprovementAction.update` は、null の拒否 → 終端状態の拒否 → 遷移の拒否 → 進捗の検証 → 置き換えの順にし、拒否した場合はどの項目も変わらない
- 楽観ロックの失敗は、サービスで改善アクション用の文言（"Improvement action was updated by another request"）の `IllegalStateException` に変換する。既存ハンドラーの `OptimisticLockingFailureException` の文言はリリース計画用のため
- 要求本文に version は持たせない。#778・#784 と同じく、サーバー側の version で同時の更新を検出する
- 値が変わらない更新でもイベントを発行する。#784 と同じ扱いで、UC に例外の定めはない
- 進捗の桁数は `ImprovementAction.PROGRESS_MAX_LENGTH` を正とし、`@Size`・`@Column(length)`・テストが参照する（ADR-002）。マイグレーションの DDL は数値を書き、テストが定数と比べる

## 実装内容

- spi: `ImprovementAction` に `PROGRESS_MAX_LENGTH`・`progress`・`update` を追加。`ImprovementActionStatus` に `isTerminal`・`canTransitionTo` を追加。`ImprovementActionUpdated`（EVT-AD-013）を追加
- internal: `UpdateImprovementActionRequest`・`UpdateImprovementActionCommand`・`UpdateImprovementActionCommandService` を追加（すべてパッケージプライベート）。`ImprovementActionRepository` に `findByIdAndRetrospectiveId`、`NotFoundExceptions` に `improvementActionOf` を追加。`ImprovementActionCommandController` に PUT を追加。`ImprovementActionResponse` に `progress` を追加。`ReleasePlanExceptionHandler`・`ReleasePlanPermissionDeniedException` は Javadoc だけを直した
- Flyway: `V20261222100000__add_progress_to_improvement_actions.sql` を追加した（`progress VARCHAR(2000)`、NULL 可）。spec は「原則不要」とするが、P1 で進捗を保存する列が必要になったため追加した。適用済みの `V20261221100000` は書き換えない

## 影響範囲

- releaseManagement モジュール内の追加と変更、および ag のマイグレーション 1 本の追加だけ
- 記録 API（UC-AD-019、POST）の振る舞いは変えていない。応答に `progress` の項目が加わる（記録直後は null）
- 他事業領域の型・テーブルは参照しない。権限の判定は既存のポート `ReleasePlanningRoleCheck.isScrumMasterOrDeveloper` を使う

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ImprovementActionStatusTransitionTest` | small | 終端状態は効果確認中だけ。遷移表（前進・同じ状態・飛び越し・後戻り・終端からの遷移） |
| `ImprovementActionUpdateTest` | small | 置き換え・保持する項目・遷移・終端状態の拒否（検証より先）・進捗の検証・拒否したときに値が変わらないこと |
| `UpdateImprovementActionCommandServiceTest` | small | 判定の順序、SM と開発者だけに許す、レトロスペクティブへの所属、終端状態・遷移、楽観ロックの変換、保存の後に 1 回だけ発行、イベントの内容 |
| `UpdateImprovementActionControllerTest` | small | 200・400（必須・桁・状態のコード値・ID 3 種・本文）・404・403・409 |
| `ImprovementActionProgressMigrationTest` | small | 追加スクリプトのバージョン、`progress` 列の桁と NULL 可 |
| `ImprovementActionCommandControllerTest`（組み立てを変更） | small | 記録 API の振る舞いが変わらないこと |
| `UpdateImprovementActionMediumTest` | medium | API から DB の行（JDBC で読み直す）・イベントの受信まで。役割ごとの結果、404・400・409 で何も変わらないこと、別のレトロスペクティブの改善アクションは 404、本文のアクション名などは無視すること、未着手から効果確認中まで順に更新できること |

## テスト結果

- `./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'`: 成功（843 件、失敗 0。新しい small テスト 78 件を含む）
- `./gradlew :backend:mediumTest --tests '...UpdateImprovementActionMediumTest' --tests '...RecordImprovementActionMediumTest'`: 成功（21 件・15 件、失敗 0）
- `./gradlew :backend:test`: 成功（5742 件、失敗 0、スキップ 1。`ArchitectureTest`・`ModulithTest` を含む）

## 未対応・確認事項

- 画面 SCR-026 と、基本フロー1〜3・7 は作らない（P7）
- アクション名・内容・担当者・期限の更新は作らない（P4）。優先度・効果は #792 R9 と同じく作らない
- EVT-AD-013 の処理フローにある通知送信は、対応する UC がないため作らない
- 参照 API（UC-AD-021）は別の UC
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
- テストのスキーマは Hibernate の create-drop で作るため、追加したマイグレーションの実際の DB への適用はテストでは確かめていない（スクリプトの内容をテストで確かめる）
