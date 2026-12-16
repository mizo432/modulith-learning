# Issue #794 UC-AD-021 改善アクションを参照する 実装計画

## 対象

- UC-AD-021「改善アクションを参照する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-08 レトロスペクティブの管理）
- 説明: 登録された改善アクションの一覧・詳細を確認する
- 関連アクター: ACT-01（従業員）、ACT-02（プロダクトオーナー）、ACT-03（スクラムマスター）、ACT-04（開発チーム）、ACT-05（トラッキング担当）
- 前置条件: 1. ログイン済みであること 2. 改善アクション（INF-AD-09）が存在すること
- 基本フロー: 1. 画面（SCR-026）にアクセスする → 2. 改善アクションの一覧を表示する → 3. 改善アクションを選ぶ → 4. 詳細を表示する → 5. 確認する
- 代替フロー・関連イベント: なし
- 制約1: ログインユーザーは参照権限を持つ

## 前提

- 仕様: `spec794-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-021 改善アクションを参照する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-08 レトロスペクティブの管理.md`（アクティビティ5「改善アクション参照」の担当は ACT-03・ACT-04。制約2「改善アクションの記録・更新は SM と開発者のみ」）
- #792（UC-AD-019 改善アクションを記録する）・#793（UC-AD-020 改善アクションを更新する）の `ImprovementAction` 集約・`ImprovementActionQueryService`・`ImprovementActionRepository`・`ImprovementActionResponse` と、テーブル `undecided_ag.improvement_actions` を使う。参照に必要な列はそろっているため、マイグレーションは追加しない
- 項目辞書・物理データモデルには改善アクションの定義がない（「改善アクション」「improvement」で該当なし）。#792 R1〜R11、#793 P1〜P6、#791 X1〜X5 を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. T1: `internal/ImprovementActionQueryService` のクラスの Javadoc から「参照の UC（UC-AD-021）は範囲外のため findById だけを持つ」を除き、「各メソッドの用途はメソッドの Javadoc に書く」に書き換えた
2. T2: `internal/ImprovementActionResponse` の Javadoc に、記録・更新のコマンド API（UC-AD-019・UC-AD-020）と参照 API（UC-AD-021）で同じ形を返すことを加えた
3. T3: `internal/ReleasePlanningPermissions` のクラスの Javadoc に、改善アクションの参照（UC-AD-021）も役割を求めないことを加えた（V2）

いずれも Javadoc だけの変更。このワークフローではテスト作成の工程が整理より先に新しいテスト 3 ファイルを作っており、それらは本番の型・メソッドがないためコンパイルできない。そのため整理のたびの確認は `./gradlew :backend:compileJava`（成功）とし、releaseManagement のテスト一式は実装の後に `--rerun` で実行した（結果の節）。#791 のようにテストを作業ツリーの外へ退避して整理ごとにテストを流すことはしていない。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型・メソッドがないことだけを理由に失敗する（Red。エラー 16 件）ことを確かめた。足りなかったのは `ImprovementActionQueryController`、`ImprovementActionQueryService.findAll`・`getByRetrospectiveIdAndId` と、リポジトリ 2 つを受け取るコンストラクタ、`ImprovementActionRepository.findAllByOrderByCreatedAtDescIdDesc`
- 実装して Green にした（結果の節）

## RDRA 資料間の食い違いと解決

spec794-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性・制約の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| V1 | 参照できるアクターが、UC では ACT-01〜05、BUC-AD-08 のアクティビティ5「改善アクション参照」では ACT-03・04 | UC の 5 アクターすべてに許す | UC 本文を正本とする（優先順位 3）。BUC 制約2「SM と開発者のみ」の対象は記録・更新で、参照ではない。#791 X1 と同じ |
| V2 | spec は「ACT-01〜ACT-05 のロールチェックは既存の ReleasePlanningPermissions の仕組みに倣う」としているが、`ReleasePlanningRoleCheck` が判定できるのは PO・SM・開発者だけ | 参照ではプロダクトでの役割を求めない。そのことと理由を `ReleasePlanningPermissions` のクラスの Javadoc に書く。何もしない判定メソッドや、操作者 ID のパラメータは追加しない。`ImprovementActionQueryService` に `ReleasePlanningRoleCheck` を依存として加えない | 役割で判定すると ACT-01（従業員）・ACT-05（トラッキング担当）を拒否してしまい、UC に反する。#791 X2・#789 W1 と同じ扱い |
| V3 | 画面 SCR-026 と、基本フロー1・3・5 の画面操作 | 画面は作らず、API だけを作る | spec は frontend の変更を禁じている。画面仕様は正本ではない（優先順位 4） |
| V4 | 状態・レトロスペクティブによる絞り込み | 絞り込まず、全状態・全レトロスペクティブの改善アクションを返す | UC にも spec にも条件がない。基本フロー2 にレトロスペクティブを選ぶ手順がない。#791 X5・#789 W3 と同じ |
| V5 | INF-AD-09 の任意属性「優先度」「効果」 | 返さない。列も追加しない | 列がなく、書き込む UC もない（#792 R9）。spec は Flyway を原則不要としている |

## 設計判断

- 一覧は `GET /api/v1/improvement-actions` とし、全レトロスペクティブの改善アクションを返す。基本フロー2 にレトロスペクティブを選ぶ手順がないため（レトロスペクティブ・フィードバックの一覧と同じ）
- 詳細は `GET /api/v1/retrospectives/{retrospectiveId}/improvement-actions/{improvementActionId}` とし、更新 API（PUT）と同じリソースのアドレスにする。`/api/v1/improvement-actions/{id}` は同じリソースのアドレスが 2 つになるため作らない
- 詳細ではレトロスペクティブの存在を先に確かめ、ない場合は "Retrospective not found: {id}"、レトロスペクティブはあるがそこに属する改善アクションがない場合（別のレトロスペクティブに属する場合を含む）は "Improvement action not found: retrospective {id}, improvement action {id}" の 404 にする（既存の `NotFoundExceptions.retrospective`・`improvementActionOf` を使う。フィードバックの詳細と同じ形）
- 詳細ではスプリントの存在を確かめない。UC の前置条件は改善アクションの存在だけで、確かめると一覧と詳細の結果が食い違う（#791 と同じ判断）
- 一覧は作成日時の降順、同じ時刻なら ID の降順にし、毎回同じ順で返す（レトロスペクティブ・フィードバックの一覧と同じ）
- 応答は既存の `ImprovementActionResponse` を使う。形を変えないため、POST・PUT の応答も変わらない
- GET は新しい `ImprovementActionQueryController` に置き、既存のコマンドコントローラーには加えない（`ArchitectureTest` の CQRS 規則）
- 参照サービスは `@Transactional(readOnly = true)` のままとし、依存はリポジトリだけにする（`ReleasePlanningRoleCheck`・スプリントのポート・イベントの発行者を加えない）
- 既存の `findById` はコマンドコントローラーが応答の読み直しに使っているため残す
- ID は `RequestIds.of` で変換し、数値でない場合は 400 にする。例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた

## 実装内容

- internal: `ImprovementActionQueryController` を追加（パッケージプライベート、GET だけ）。`ImprovementActionQueryService` に `RetrospectiveRepository` の依存と `findAll`・`getByRetrospectiveIdAndId` を追加。`ImprovementActionRepository` に `findAllByOrderByCreatedAtDescIdDesc` を追加。`ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた。Tidy First の T1〜T3
- spi・Flyway・frontend・記録と更新（コマンド側）: 変更なし

## 影響範囲

- releaseManagement モジュール内の追加と変更だけ。改善アクションの記録・更新 API と、ほかのリリース管理の API の振る舞いは変えていない
- 他事業領域の型・テーブルは参照しない（sprintExecution のスプリントは ID だけで扱う）

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ImprovementActionQueryServiceTest` | small | 一覧はリポジトリの順のまま返すこと、空の一覧、レトロスペクティブに属する改善アクションの取得、レトロスペクティブがない 404（改善アクションを照会しない）、改善アクションがない 404、既存の `findById` の維持。依存がリポジトリだけであること |
| `ImprovementActionQueryControllerTest` | small | 一覧の順序、全項目（ID は文字列、未入力の進捗は null、期限・作成日時・更新日時）、空の配列、詳細（進捗あり・なし）、404 の 2 種類、数値でない ID の 400 の 2 種類（サービスを呼ばない） |
| `ViewImprovementActionMediumTest` | medium | 実 DB での並び順と、状態・レトロスペクティブで絞り込まないこと、一覧と詳細の内容、sprintExecution に存在しないスプリントのレトロスペクティブ（PO・SM・開発者がいない）でも操作者を指定せずに参照できること、別のレトロスペクティブに属する改善アクションの 404、レトロスペクティブがない 404、数値でない ID の 400、参照の前後で状態・進捗・version・更新日時が変わらず EVT-AD-012・EVT-AD-013 も発行しないこと |

## 結果

- Tidy First の各回の後: `./gradlew :backend:compileJava` が成功
- releaseManagement の small テスト（`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*' --rerun`）: 910 件、失敗 0（`ImprovementActionQueryServiceTest` 6 件、`ImprovementActionQueryControllerTest` 9 件を含む）
- small テスト（`./gradlew :backend:test --rerun`）: 5757 件、失敗 0、スキップ 1。スキップは既存の `ModulithTest#createModulithsDocumentation`（`@Disabled`）で、今回の変更とは関係しない。`ArchitectureTest`（CQRS 規則を含む）と `ModulithTest` も通った
- medium テスト（`./gradlew :backend:mediumTest --tests '*ViewImprovementActionMediumTest' --tests '*RecordImprovementActionMediumTest' --tests '*UpdateImprovementActionMediumTest' --rerun`）: `ViewImprovementActionMediumTest` 8 件・`RecordImprovementActionMediumTest` 15 件は失敗 0。同じ実行で `UpdateImprovementActionMediumTest` 21 件はアプリケーションのコンテキストを起動できずに失敗した（原因は Testcontainers の PostgreSQL への接続で起きた `PSQLException`「SSL接続のセットアップ中に、エラーが起こりました」）。同じクラスだけを `--rerun` で実行し直したところ、21 件とも失敗 0 で通った
- 誤った実装を入れてテストが失敗することの確認（#791 で行ったもの）は、今回は行っていない

## 未対応・確認事項

- 画面 SCR-026 と、基本フロー1・3・5 の画面操作は作らない（V3）
- 優先度・効果は返さない（V5）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
