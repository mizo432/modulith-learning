# Issue #781 UC-AD-008 デプロイ結果を参照する 実装計画

## 対象

- UC-AD-008「デプロイ結果を参照する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-03）
- 説明: デプロイの成功・失敗・ロールバック状況を確認する
- 関連アクター: ACT-02 プロダクトオーナー・ACT-04 開発チーム・ACT-05 トラッキング担当
- 前置条件: ログイン済みであること、デプロイ結果（INF-AD-03）が存在すること
- 基本フロー: 1. デプロイ管理画面（SCR-023）にアクセスする → 2. デプロイ結果の一覧を表示する → 3. デプロイ結果を選択する → 4. デプロイ結果の詳細を表示する → 5. 内容を確認する
- 代替フロー・関連イベント: なし
- 後置条件: デプロイ結果の詳細がユーザーに表示される
- 制約1: 表示権限 — ログインユーザーは参照権限を持つこと
- 制約2: 外部システム連携 — ES-04（CI/CD パイプライン）との連携が必要

## 前提

- 仕様: `spec781-task.md`
- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-008 デプロイ結果を参照する.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-03 デプロイ結果_情報属性一覧.md`。状態（デプロイ中・成功・失敗・ロールバック）を遷移させるユースケースは UC-AD-007 だけ。リリース計画（INF-AD-01）とは多対1
- 物理データモデルに deploy_results の定義はない（`docs/plans/issue-780-plan.md`）。列は `backend/src/main/resources/db/migration/ag/V20261215100000__add_deploy_results_table.sql` に従う
- #776（リリースの参照）・#779（リリースノートの参照）・#780（デプロイの実行）の決定を引き継ぐ（`docs/plans/issue-776-plan.md`、`docs/plans/issue-779-plan.md`、`docs/plans/issue-780-plan.md`）

## 既存のクエリ側との差分

| 基本フロー | 既存 | 今回 |
|------------|------|------|
| 2. 一覧を表示する | なし（`DeployResultQueryService` はデプロイ実行の応答の読み直しに使う ID 指定の `findById` だけ） | `GET /api/v1/deploy-results` を追加する |
| 3・4. 選択して詳細を表示する | なし（デプロイ結果の API は POST だけ） | `GET /api/v1/deploy-results/{deployResultId}` を追加する |

## Tidy First（振る舞いを変えない整理）

1. T1: `DeployResultQueryService` のクラスの Javadoc を、デプロイ実行（UC-AD-007）の読み直しと、デプロイ結果の参照（UC-AD-008）の両方の用途を表す文言にした
2. T2: `DeployResultResponse` の Javadoc を、デプロイ実行の 201 の応答と、参照の応答の両方に使うことを表す文言にした
3. T3: `ReleasePlanExceptionHandler` のクラスの Javadoc と `handleEntityNotFound` の Javadoc を、デプロイ結果の参照（UC-AD-008）を含む文言にした

テストを先に書いたため（新しいテストが未実装の型とメソッドを参照し、テストのコンパイルが失敗する Red の状態）、整理の直後は新しいテスト 3 ファイルを作業ツリーの外へ一時的に退避し、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` で既存の small テスト（312 件）がすべて通ることを確かめてから、テストを元に戻した。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| V1 | 参照できるアクターが、UC では ACT-02・04・05、BUC-AD-03 のアクティビティ2「デプロイ結果参照」では ACT-04 だけ | 3 アクターすべてに許し、プロダクトでの役割で絞り込まない | UC 本文が正本で、spec も 3 アクターを明記している。BUC-AD-03 の制約2「デプロイの実行は開発者のみ可能」は実行（UC-AD-007）についての制約 |
| V2 | spec の「ReleasePlanningRoleCheck / ReleasePlanningPermissions の仕組みに合わせる」と「UC の ACT-02／ACT-04／ACT-05 を満たす」が両立しない | 参照では `ReleasePlanningRoleCheck` も `ReleasePlanningPermissions` も使わない。ログインの判定は API Gateway に任せる | `ReleasePlanningRoleCheck` が判定できるのは PO・開発者だけ（`isProductOwnerOrDeveloper`・`isDeveloper`）。ACT-05 はアクター一覧に定義がなく、判定する実装もないため、使うと ACT-05 が拒否される。アクターの充足を優先する。#776・#779 V2 の先例と、AGENTS.md の認証・認可の方針に合わせる。UC 制約1 の「ログインユーザーは参照権限を持つ」も満たす |
| V3 | UC 制約2「ES-04 との連携が必要」 | 参照の中では ES-04 に問い合わせない。UC-AD-007 が ES-04 から受け取って登録した結果を表示する | 基本フローに ES-04 へ問い合わせる手順がない。INF-AD-03 の状態を遷移させるのは UC-AD-007 だけで、参照で状態を変えると項目辞書に反する。関連イベントも「-」 |
| V4 | SCR-023 が、UC では「デプロイ管理」画面、UC複合図では「Epic / Release Retrospective」 | UC 本文を正とする。画面は今回作らず、backend の API だけを作る | 画面仕様は正本ではない。#780 D6 と同じ判断 |
| V5 | 状態（デプロイ中・成功・失敗・ロールバック）で表示を絞るか | 絞らず、4 つとも返す | UC・BUC・spec のどれにも条件がない。UC の説明が成功・失敗・ロールバックの状況の確認を求めている。#779 V5 と同じ判断 |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| 一覧の API | `GET /api/v1/deploy-results`。全件を配列で返す。0 件なら 200 と `[]` | 基本フロー2 にプロダクトや計画を選ぶ手順がない。#779 の `GET /api/v1/release-notes` と同じ形 |
| 詳細の API | `GET /api/v1/deploy-results/{deployResultId}`。存在しなければ 404、数値でない ID は 400（いずれも RFC 9457） | 計画とデプロイ結果は多対1で、デプロイ結果は自身の ID で特定できる（INF-AD-03 の個体指定子は ID）。計画と 1 対 1 のリリースノートとは違い、計画の ID をパスに含めると 2 つの ID が食い違う場合の扱いという UC にない判断が増える |
| 絞り込み・ページング | 設けない | UC にも spec にも記述がない。#776・#779 と同じ |
| 並び順 | 作成日時の降順、同じ時刻なら ID の降順 | UC に指定がない。#776・#779 の先例（`findAllByOrderByCreatedAtDescIdDesc`）に合わせ、毎回同じ順にする。作成日時はデプロイ開始日時と同じ値になる |
| 応答 | 既存の `DeployResultResponse` を使う | INF-AD-03 の全属性（ID・環境・バージョン・状態・開始日時・終了日時・ロールバック手順・エラーメッセージ・実行者・作成日時・更新日時）と計画の ID を持つ。spec の「DeployResultResponse を拡張する形を基本」に沿い、変えないため POST の契約も変わらない。#779 で参照専用の応答を作ったのは INF-AD-02 の必須属性（リリース名・バージョン）が計画側にあったためで、INF-AD-03 にはそうした属性がない |
| 参照権限 | プロダクトでの役割で絞り込まない（V1・V2） | UC の関連アクター 3 つを満たす |
| 読み取り専用 | `DeployResultQueryService` は `@Transactional(readOnly = true)` で、ES-04 のクライアントもイベントの発行者も持たない | 参照系ユースケースで、関連イベントは「-」。状態を遷移させるのは UC-AD-007 だけ（V3） |
| CQRS | クエリ専用の `DeployResultQueryController` を新しく作る | `ArchitectureTest` の CQRS の規則で、Query と Command を同じ RestController に置けない |
| 例外の変換 | 既存の `ReleasePlanExceptionHandler` の `assignableTypes` に `DeployResultQueryController` を加える | 404・400 を既存のリリース管理 API と同じ RFC 9457 の形で返す |
| 永続化 | Flyway マイグレーションは追加しない | 参照に必要な列は `V20261215100000__add_deploy_results_table.sql` にすべてある |

## 実装内容

- internal（すべてパッケージプライベート）
  - 新規: `DeployResultQueryController`（一覧と詳細の GET）
  - 変更: `DeployResultRepository`（`findAllByOrderByCreatedAtDescIdDesc`）、`DeployResultQueryService`（`findAll` と `getById` を追加。既存の `findById` はデプロイ実行 API が使うため残す。Tidy T1）、`NotFoundExceptions`（`deployResult`）、`ReleasePlanExceptionHandler`（`assignableTypes` に `DeployResultQueryController` を追加、Tidy T3）、`DeployResultResponse`（Tidy T2 の Javadoc だけ）

## 影響範囲

- 新しい API: `GET /api/v1/deploy-results`、`GET /api/v1/deploy-results/{deployResultId}`
- 変えない API: デプロイ実行の POST（`DeployResultResponse` の形とフィールド）、リリース計画・リリースノートの API
- 他のモジュールへの新しい依存、新しいイベント、DB の変更はない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `DeployResultQueryServiceTest`（新規） | small | 一覧がリポジトリの順のまま返ること（ID の大小と逆の順）、0 件、詳細の成功、存在しない場合の 404 の例外、既存の `findById` |
| `DeployResultQueryControllerTest`（新規） | small | 一覧の 200（サービスの順のまま、4 つの状態、全属性、ID が文字列、任意項目が null）、空の配列、詳細の 200、404・400 の problem+json と title、数値でない ID でサービスを呼ばないこと |
| `ViewDeployResultMediumTest`（新規。`@Tag("medium")`、`@Import(TestcontainersConfiguration.class)`） | medium | 実 DB で、PO も開発者もいないプロダクトの計画のデプロイ結果が、操作者を指定せずに 200 になること。一覧の順序（作成日時と ID の大小を逆にした 4 つの状態の行）と内容、詳細で指定した ID の結果だけを返すこと（ロールバックした結果のエラーメッセージと終了日時、デプロイ中の結果の null）、参照の前後で行の状態と version が変わらないこと、404（デプロイ結果が見つからない例外から作った応答であること）、400 |

アサーションは AssertJ だけを使う。検証コマンドは `./gradlew :backend:test` と `./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*'`。

## 未対応・確認事項

- SCR-023 の画面（frontend）は作っていない（V4）
- api-gateway は `/api/v1/**` を通していない（既存のリリース管理 API すべてに共通する未対応事項）
