# Issue #784 UC-AD-011 成功指標を更新する 実装計画

## 対象

- UC-AD-011「成功指標を更新する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-05 成功指標の管理）
- 説明: #783（UC-AD-010）で定義した成功指標の目標値・測定方法を修正する
- 関連アクター: ACT-02（プロダクトオーナー）。BUC-AD-05 制約2 により、成功指標を定義・更新できるのは PO だけ
- 前置条件: 1. ログイン済みであること 2. 成功指標（INF-AD-05）が存在すること
- 基本フロー: 1〜3. 成功指標管理画面で対象の指標を選び、編集を始める → 4. 目標値・測定方法・頻度を修正する → 5. 保存する → 6. 成功指標（INF-AD-05）を更新する → 7. 更新完了メッセージを表示する
- 代替フロー 4a: 必須項目が未入力の場合はエラーメッセージを表示し、利用者が修正して再試行する
- 後置条件: 成功指標（INF-AD-05）が更新され、EVT-AD-008「成功指標が更新された」が発行される（基本フロー6の完了後）
- 制約1: 目標値・測定方法は必須。制約2: 目標値は正の整数
- BUC-AD-05 制約1: 目標値・測定方法・頻度は必須。制約2: 定義・更新は PO のみ

## 前提

- 仕様: `spec784-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-011 成功指標を更新する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-05 成功指標の管理.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-05 成功指標_情報属性一覧.md`
- イベント: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.イベント/EVT-AD-008 成功指標が更新された_イベント属性一覧.md`（正本ではない）
- 物理データモデルに INF-AD-05 の定義はない（`docs/plans/issue-783-plan.md` の「前提」）。テーブル `undecided_ag.release_success_metrics` は #783 のマイグレーション（`V20261217100000__add_release_success_metrics_table.sql`）にあり、更新に必要な列・version 列・CHECK 制約がそろっているため、マイグレーションは追加しない
- AG-06 成果適応のステートマシン図に成功指標の状態はない
- #783 の決定（R1〜R12）を引き継ぐ。このワークツリーは #783 の上に積まれている

## Tidy First（振る舞いを変えない整理）

1. T1: `ReleaseSuccessMetricCommandController` のクラスの Javadoc が「成功指標の更新系API（UC-AD-010 成功指標を定義する）」と UC を列挙していたため、「成功指標（INF-AD-05）のコマンド API。各操作の UC はメソッドの Javadoc に書く」にした
2. T2: `ReleaseSuccessMetricQueryService` のクラスの Javadoc が「成功指標定義 API（UC-AD-010）が登録した指標を読み直して」としていたため、「成功指標のコマンド API が保存した指標を読み直して」にした
3. T3: `ReleaseSuccessMetricResponse` のクラスの Javadoc が「UC-AD-010 の 201 の応答」としていたため、「成功指標のコマンド API の応答」にした

いずれも Javadoc だけの変更。整理の間は新しいテストを作業ツリーの外へ退避し、`ReleaseSuccessMetricCommandControllerTest` を HEAD の内容に戻して、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が BUILD SUCCESSFUL（失敗 0）になることを確かめてから、新しいテストを戻した（退避前と同じ内容であることを `cmp` で確かめた）。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型・メソッドがないことだけを理由に失敗する（Red。エラー 45 件、すべて「シンボルを見つけられません」）ことを確かめた。足りなかったのは `ReleaseSuccessMetric.update`、`ReleaseSuccessMetricStatus.isTerminal`、`ReleaseSuccessMetricUpdated`、`UpdateReleaseSuccessMetricCommand`、`UpdateReleaseSuccessMetricCommandService`、`ReleaseSuccessMetricRepository.findByIdAndReleasePlanId`
- 実装後、releaseManagement の small テスト 535 件（新しいテスト 65 件を含む）と、medium テスト（`UpdateReleaseSuccessMetricMediumTest` 19 件、`DefineReleaseSuccessMetricMediumTest` 15 件、`UpdateReleaseNoteMediumTest` 14 件）が通ることを確かめた

## RDRA 資料間の食い違いと解決

spec784-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| U1 | INF-AD-05 の状態遷移表は、測定中・達成・未達成への遷移のトリガーを UC-AD-011 としているが、UC 本文の基本フローに状態の変更はない | 更新では状態を変えない | UC 本文を正本とする（優先順位 3）。遷移の条件（現状値の測定）は UC に定めがない |
| U2 | 終端状態 | 達成（ACHIEVED）だけを終端状態とし、更新は 409。定義済・測定中・未達成は更新できる | 状態遷移表で、達成の遷移先は「-」、未達成の遷移先は測定中。spec「終端状態は完全不変→409」 |
| U3 | 頻度の必須性（UC 制約1 は目標値・測定方法だけを挙げる） | 必須 | BUC-AD-05 制約1。UC は任意とは書いておらず、基本フロー4 の修正項目に頻度を含む。#783 R2 と同じ |
| U4 | 指標名・単位を更新するか | 更新しない。本文に含まれていても無視する | UC 基本フロー4 と BUC の対象は目標値・測定方法（・頻度）だけ。指標名は INF-AD-05 の同一性の基準 |
| U5 | EVT-AD-008 の「更新内容」（String 2000）と「更新者」（String 255） | 更新内容は、更新後の目標値・測定方法・測定頻度の 3 項目として持つ。更新者は従業員の Snowflake ID で持つ。受信側が計画を特定できるよう計画 ID も持つ | EVT 属性一覧は正本ではない。先例は `ReleaseNoteUpdated`（#778 C1）と #783 R10 |
| U6 | 更新者を INF-AD-05 に保存するか | 保存しない（イベントにだけ持つ） | INF-AD-05 に更新者の属性はない。リリースノートの更新も同じ扱い |

## 設計判断

- API は `PUT /api/v1/release-plans/{releasePlanId}/success-metrics/{successMetricId}` とし、200 で更新後の成功指標を返す。本文は `{actorEmployeeId, targetValue, measurementMethod, measurementFrequency}`。定義 API と同じ階層にし、PO の判定に必要な計画をパスから得る。AG-01 の `/api/v1/success-metrics` とは衝突しない
- 更新は既存の `ReleaseSuccessMetricCommandController` に加えた。作成と更新を 1 つのコントローラーにまとめた先例（`ReleaseNoteCommandController`）があり、例外ハンドラーの `assignableTypes` にこのコントローラーがすでに入っている
- 処理の順序は 入力の検証（400）→ 計画の存在（404）→ PO の判定（403）→ 計画に属する成功指標の存在（404）→ 終端状態（409）→ 値の検証と置き換え（400）→ `saveAndFlush`（楽観ロックの失敗は 409）→ EVT-AD-008 の発行。#778 の先例に合わせ、権限のない操作者に成功指標の有無を明かさない
- 成功指標は `findByIdAndReleasePlanId` で取得し、別の計画に属する指標は存在しないものとして 404 にする
- `ReleaseSuccessMetric` の目標値・測定方法・測定頻度の列から `updatable = false` を外した。外さないと JPA がこれらの列を UPDATE 文から除き、DB の値が変わらない。指標名・単位・計画 ID・作成者・作成日時は `updatable = false` のまま
- `ReleaseSuccessMetric.update` は、null の拒否 → 終端状態の拒否 → 3 項目の検証 → 置き換えの順にし、拒否した場合はどの項目も変わらない。検証の規則は `define` と共有する private メソッドに抜き出した（`define` の検証の順序と規則は変えていない）
- 楽観ロックの失敗は、サービスで成功指標用の文言（"Success metric was updated by another request"）の `IllegalStateException` に変換する。既存ハンドラーの `OptimisticLockingFailureException` の文言はリリース計画用のため
- 要求本文に version は持たせない。リリースノートの更新と同じく、サーバー側の version で同時の更新を検出する
- 値が変わらない更新でもイベントを発行する。リリースノートの更新と同じ扱いで、UC に例外の定めはない
- 区分値・桁数は `ReleaseSuccessMetric` と `ReleaseSuccessMetricStatus` の定数を正とし、検証・`@Column(length)`・テストが参照する（ADR-002・ADR-003）

## 実装内容

- spi: `ReleaseSuccessMetric` に `update` を追加し、3 列の `updatable = false` を外した。`ReleaseSuccessMetricStatus` に `isTerminal` を追加。`ReleaseSuccessMetricUpdated`（EVT-AD-008）を追加
- internal: `UpdateReleaseSuccessMetricRequest`・`UpdateReleaseSuccessMetricCommand`・`UpdateReleaseSuccessMetricCommandService` を追加（すべてパッケージプライベート）。`ReleaseSuccessMetricRepository` に `findByIdAndReleasePlanId`、`NotFoundExceptions` に `successMetricOf` を追加。`ReleaseSuccessMetricCommandController` に PUT を追加。`ReleasePlanExceptionHandler`・`ReleasePlanningPermissions` は Javadoc だけを直した
- Flyway: 追加なし

## 影響範囲

- releaseManagement モジュール内の追加と変更だけ。定義 API（UC-AD-010）とリリース計画・リリースノート・デプロイの API の振る舞いは変えていない
- AG-01 の成功指標（クラス・テーブル・API）は変えていない
- 他事業領域の型・テーブルは参照しない。権限の判定は既存のポート `ReleasePlanningRoleCheck.isProductOwner` を使う

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ReleaseSuccessMetricStatusTerminalTest` | small | 終端状態は達成だけ |
| `ReleaseSuccessMetricUpdateTest` | small | 置き換え・保持する項目・状態ごとの扱い・終端状態の拒否（検証より先）・入力の検証・拒否したときに値が変わらないこと |
| `UpdateReleaseSuccessMetricCommandServiceTest` | small | 判定の順序、PO だけに許す、計画への所属、終端状態、楽観ロックの変換、保存の後に 1 回だけ発行、イベントの内容 |
| `UpdateReleaseSuccessMetricControllerTest` | small | 200・400（必須・目標値・桁・形式・ID 3 種・本文）・404・403・409 |
| `ReleaseSuccessMetricCommandControllerTest`（組み立てだけ変更） | small | 定義 API の振る舞いが変わらないこと |
| `UpdateReleaseSuccessMetricMediumTest` | medium | API から DB の行（JDBC で読み直す）・イベントの受信まで。権限・404・400・409 で何も変わらないこと、別の計画の指標は 404、本文の指標名・単位は無視すること |

## 未対応・確認事項

- 画面 SCR-025 と、基本フロー1〜3・7（画面操作と更新完了メッセージ）は作らない。画面仕様は正本ではなく、spec の対象はバックエンド（#783 R7 と同じ）
- 状態遷移（測定中・達成・未達成への遷移）と現状値の記録は作らない（U1）
- 指標名・単位の更新は作らない（U4）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
