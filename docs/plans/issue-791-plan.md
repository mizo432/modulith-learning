# Issue #791 UC-AD-018 レトロスペクティブを参照する 実装計画

## 対象

- UC-AD-018「レトロスペクティブを参照する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-08 レトロスペクティブの管理）
- 説明: 過去の振り返り・改善アクションを確認する
- 関連アクター: ACT-01（従業員）、ACT-02（プロダクトオーナー）、ACT-03（スクラムマスター）、ACT-04（開発チーム）、ACT-05（トラッキング担当）
- 前置条件: 1. ログイン済みであること 2. レトロスペクティブ（INF-AD-08）が存在すること
- 基本フロー: 1. レトロスペクティブ画面（SCR-026）にアクセスする → 2. レトロスペクティブの一覧を表示する → 3. レトロスペクティブを選ぶ → 4. 詳細を表示する → 5. 確認する
- 代替フロー・関連イベント: なし
- 後置条件: レトロスペクティブの詳細がユーザーに表示される
- 制約1: ログインユーザーは参照権限を持つ

## 前提

- 仕様: `spec791-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-018 レトロスペクティブを参照する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-08 レトロスペクティブの管理.md`（アクティビティ2「レトロスペクティブ参照」の担当は ACT-03・ACT-04。制約2「改善アクションの記録・更新は SM と開発者のみ」）
- #790（UC-AD-017 レトロスペクティブを記録する）の `Retrospective` 集約・`RetrospectiveQueryService`・`RetrospectiveRepository`・`RetrospectiveResponse` と、テーブル `undecided_ag.retrospectives`（`V20261220100000__add_retrospectives_table.sql`）を使う。参照に必要な列はそろっているため、マイグレーションは追加しない
- #790 の R1〜R10、#789 の W1〜W4 を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. T1: `internal/RetrospectiveRepository` のクラスの Javadoc に、情報 ID（INF-AD-08）と「各メソッドの用途はメソッドの Javadoc に書く」を加えた（参照用のメソッドを足す前の整理）
2. T2: `internal/RetrospectiveResponse` の Javadoc に、記録のコマンド API と参照の API で共用することを加えた
3. T3: `internal/ReleasePlanExceptionHandler.handleEntityNotFound` の Javadoc の「別の計画に属する情報を計画の下のパスで指定した場合」を、スプリントの下のパスも含む「親の情報（計画・スプリントなど）の下のパスで、その親に属さない情報を指定した場合」に書き直した

いずれも Javadoc だけの変更。整理の間は新しいテスト 3 ファイルを作業ツリーの外へ退避し、整理のたびに `./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*' --rerun` が成功（701 件、失敗 0）することを確かめた。Javadoc だけの変更ではバイトコードが変わらず test タスクが最新扱いになるため、毎回 `--rerun` を付けた。退避したテストは、戻した後に退避前と同じ内容であることを `cmp` で確かめた。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型・メソッドがないことだけを理由に失敗する（Red。エラー 20 件）ことを確かめた。足りなかったのは `RetrospectiveQueryController`、`RetrospectiveQueryService.findAll`・`getBySprintId`、`RetrospectiveRepository.findAllByOrderByCreatedAtDescIdDesc`・`findBySprintId`、`NotFoundExceptions.retrospectiveOf`。Tidy First の後にも同じ 20 件であることを確かめた

## RDRA 資料間の食い違いと解決

spec791-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性・制約の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| X1 | 参照できるアクターが、UC では ACT-01〜05、BUC-AD-08 のアクティビティ2「レトロスペクティブ参照」では ACT-03・04 | UC の 5 アクターすべてに許す | UC 本文を正本とする（優先順位 3）。BUC 制約2「SM と開発者のみ」の対象は改善アクションの記録・更新で、参照ではない |
| X2 | spec は「ACT-01〜ACT-05 の参照権限を既存の ReleasePlanningPermissions の仕組みで表現する」としているが、`ReleasePlanningRoleCheck` が判定できるのは PO・SM・開発者だけ | 参照ではプロダクトでの役割を求めない。そのことと理由を `ReleasePlanningPermissions` のクラスの Javadoc に書く。何もしない判定メソッドや、操作者 ID のパラメータは追加しない。`RetrospectiveQueryService` に `ReleasePlanningRoleCheck` を依存として加えない | 役割で判定すると ACT-01（従業員）・ACT-05（トラッキング担当）を拒否してしまい、UC に反する。#785 V1・#787 W1・#789 W1 と同じ扱い |
| X3 | 説明の「改善アクション」（INF-AD-09）の表示 | 作らない。#790 R2 で改善アクションの入力として記録している Try を返す | INF-AD-09 はまだ実装されていない。記録は UC-AD-019、参照は UC-AD-021 の範囲 |
| X4 | 画面 SCR-026 と、基本フロー1・5 の画面操作 | 画面は作らず、API だけを作る | spec は frontend の変更を禁じている。画面仕様は正本ではない（優先順位 4） |
| X5 | 状態・スプリントによる絞り込み | 絞り込まず、記録済・完了の両方と全スプリントのレトロスペクティブを返す | UC にも spec にも条件がない。基本フロー2 にスプリントを選ぶ手順がない。#789 W3 と同じ |

## 設計判断

- 一覧は `GET /api/v1/retrospectives` とし、全スプリントのレトロスペクティブを返す。基本フロー2 にスプリントを選ぶ手順がないため（#785・#787・#789 と同じ）
- 詳細は `GET /api/v1/sprints/{sprintId}/retrospective` とし、記録 API（POST）と同じ単数形のパスにする。INF-AD-08 は 1 つのスプリントに 1 つで、同一性は対象 Sprint のため（リリースノートと同じ形）。`/api/v1/retrospectives/{id}` は同じリソースのアドレスが 2 つになるため作らない
- 詳細ではスプリントの存在をポート（`RetrospectiveTargetSprintQuery`）で確かめない。UC の前置条件はレトロスペクティブの存在だけで、一覧もスプリントの状態で絞り込まない。確かめると、論理削除されたスプリントのレトロスペクティブが一覧には出るのに詳細では 404 になり、一覧と詳細が食い違う。レトロスペクティブがなければ "Retrospective not found: sprint {id}" の 404 にする（記録の API のスプリントがない 404 "Sprint not found" と区別できる）
- 一覧は作成日時の降順、同じ時刻なら ID の降順にし、毎回同じ順で返す（フィードバック・成功指標・仮説検証の一覧と同じ）
- 応答は既存の `RetrospectiveResponse` を使う。形を変えないため、POST の応答も変わらない
- GET は新しい `RetrospectiveQueryController` に置き、既存のコマンドコントローラーには加えない（`ArchitectureTest` の CQRS 規則）
- 参照サービスは `@Transactional(readOnly = true)` のままとし、依存はリポジトリだけにする（`ReleasePlanningRoleCheck`・スプリントのポート・イベントの発行者を加えない）。そのため `RetrospectiveCommandController` と既存テストは変わらない
- 既存の `findById` はコマンドコントローラーが応答の読み直しに使っているため残す
- ID は `RequestIds.of` で変換し、数値でない場合は 400 にする。例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた

## 実装内容

- internal: `RetrospectiveQueryController` を追加（パッケージプライベート、GET だけ）。`RetrospectiveQueryService` に `findAll`・`getBySprintId` を追加。`RetrospectiveRepository` に `findBySprintId`・`findAllByOrderByCreatedAtDescIdDesc` を追加。`NotFoundExceptions` に `retrospectiveOf` を追加。`ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた。`ReleasePlanningPermissions` のクラスの Javadoc に X2 を書いた
- spi・Flyway・frontend・記録（コマンド側）: 変更なし

## 影響範囲

- releaseManagement モジュール内の追加と変更だけ。レトロスペクティブの記録 API と、リリース計画・リリースノート・デプロイ・利用状況・成功指標・仮説検証・フィードバックの API の振る舞いは変えていない
- 他事業領域の型・テーブルは参照しない（sprintExecution のスプリントは ID だけで扱う）

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `RetrospectiveQueryServiceTest` | small | 一覧はリポジトリの順のまま返すこと、空の一覧、スプリントのレトロスペクティブの取得、ないときは 404、404 の文言が記録の API のスプリントの 404 と区別できること、既存の `findById` の維持。依存がリポジトリだけであること |
| `RetrospectiveQueryControllerTest` | small | 一覧の順序、全項目（ID は文字列、Try は JSON の try、未入力の項目は null、作成日時と更新日時）、空の配列、詳細（全項目あり・Keep だけ）、404、数値でないスプリント ID の 400 |
| `ViewRetrospectiveMediumTest` | medium | 実 DB での並び順と、記録済・完了・スプリントで絞り込まないこと、一覧と詳細の内容、sprintExecution に存在しないスプリント（PO・SM・開発者がいない）でも操作者を指定せずに参照できること、2 つのスプリントで取り違えないこと、参照の前後で状態・version・更新日時が変わらず EVT-AD-011 も発行しないこと、レトロスペクティブがない場合の 404、数値でない ID の 400 |

## 結果

- small テスト（`./gradlew :backend:test`）: 5607 件、失敗 0、スキップ 1。スキップは既存の `ModulithTest#createModulithsDocumentation`（`@Disabled`）で、今回の変更とは関係しない。`ArchitectureTest`（CQRS 規則を含む）と `ModulithTest` も通った
- medium テスト（`./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*'`）: 229 件、失敗 0（`ViewRetrospectiveMediumTest` 7 件、`RecordRetrospectiveMediumTest` 16 件を含む）。コンテキストが起動し、ほかの API と Bean 名・パスが衝突しないことも確かめた
- 誤った実装を 3 つ同時に一時的に入れ、テストが失敗することを確かめた（確認後に元へ戻し、`cmp` で戻したことを確かめた）。入れた誤実装は、(A) 一覧を並び順のない `findAll` にする、(B) 詳細を `findById(sprintId)` で取得する、(C) 例外ハンドラーの `assignableTypes` から新しいコントローラーを外す、の 3 つ
  - small（`RetrospectiveQuery*`）: 13 件中 6 件が失敗。サービスのテストで一覧の 2 件（A）と詳細・404 の 2 件（B）、コントローラーテストで 404・400 の 2 件（C）
  - medium（`ViewRetrospectiveMediumTest`）: 7 件中 6 件が失敗。並び順のテスト（A。一覧が `[340, 310, 330, 320]` の順になった）、スプリントで参照する 200 のテスト 3 件（B。200 ではなく 500）、レトロスペクティブがない場合の 404 と数値でない ID の 400（C。500 になった）
  - 戻した後に、releaseManagement の small テスト（714 件）と `ViewRetrospectiveMediumTest`（7 件）を実行し直し、すべて通ることを確かめた

## 未対応・確認事項

- 画面 SCR-026 と、基本フロー1・5 の画面操作は作らない（X4）
- 改善アクション（INF-AD-09）は返さない（X3）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
