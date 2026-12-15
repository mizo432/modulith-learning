# Issue #789 UC-AD-016 フィードバックを参照する 実装計画

## 対象

- UC-AD-016「フィードバックを参照する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-07 フィードバックの収集）
- 説明: 収集されたフィードバックの一覧・詳細を確認する
- 関連アクター: ACT-01（従業員）、ACT-02（プロダクトオーナー）、ACT-05（トラッキング担当）
- 前置条件: 1. ログイン済みであること 2. フィードバック（INF-AD-07）が存在すること
- 基本フロー: 1. 利用状況ダッシュボード画面（SCR-024）にアクセスする → 2. フィードバックの一覧を表示する → 3. フィードバックを選ぶ → 4. 詳細を表示する → 5. 確認する
- 代替フロー・関連イベント: なし
- 後置条件: フィードバックの一覧・詳細がユーザーに表示される
- 制約1: ログインユーザーは参照権限を持つ

## 前提

- 仕様: `spec789-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-016 フィードバックを参照する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-07 フィードバックの収集.md`（アクティビティ2「フィードバック参照」の担当は ACT-01・ACT-02。制約2「フィードバックの収集は従業員とPOのみ可能」）
- 情報属性: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-07 フィードバック_情報属性一覧.md`（状態は新規・対応中・完了・保留。INF-AD-01 リリース計画と多対1）
- UC 複合図: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/UC-AD-016 フィードバックを参照する/UC複合図.md`（SCR-024「改善アクション管理」から呼ぶ。INF-AD-07 の操作は「参照」。イベントは「-」）
- `2_RDRASpec/物理データモデル.md`・`2_RDRASpec/項目辞書.md` に AD 系フィードバックの定義はない。テーブル `undecided_ag.release_feedbacks` は #788 のマイグレーション（`V20261219100000__add_feedbacks_table.sql`）にあり、参照に必要な列がそろっているため、マイグレーションは追加しない
- #788 の F1〜F8、#787 の W1〜W4 を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. T1: `internal/ReleaseFeedbackQueryService` のクラスの Javadoc が Bean 名の理由しか書いていなかったため、「各メソッドの用途はメソッドの Javadoc に書く」を加えた
2. T2: `internal/ReleaseFeedbackRepository` のクラスの Javadoc にも同じ一文を加えた（参照用のメソッドを足す前の整理）
3. T3: `spi/FeedbackStatus` の Javadoc が「UC-AD-015 が行うのは新規での登録だけ」と収集の UC の手順として書いていたため、「初期状態は新規で（INF-AD-07 状態遷移で新規の遷移元は「-」、トリガーは UC-AD-015、F4）、対応中を経て完了または保留へ遷移する」と情報の状態遷移として書き直した

いずれも Javadoc だけの変更。整理の間は新しいテスト 3 ファイルを作業ツリーの外へ退避し、整理のたびに `./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が成功（673 件、失敗 0）することを確かめた。Javadoc だけの変更ではバイトコードが変わらず test タスクが最新扱いになるため、T3 の後は `--rerun` を付けて実行し直した。退避したテストは、戻した後に退避前と同じ内容であることを `cmp` で確かめた。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型・メソッドがないことだけを理由に失敗する（Red。エラー 24 件）ことを確かめた。足りなかったのは `ReleaseFeedbackQueryController`、`ReleaseFeedbackQueryService` の 2 引数のコンストラクタ・`findAll`・`getByReleasePlanIdAndId`、`ReleaseFeedbackRepository.findAllByOrderByCreatedAtDescIdDesc`・`findByIdAndReleasePlanId`、`NotFoundExceptions.feedbackOf`。Tidy First の後にも同じ 24 件であることを確かめた

## RDRA 資料間の食い違いと解決

spec789-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性・制約の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| W1 | 参照できるアクターが、UC では ACT-01・02・05、BUC-AD-07 のアクティビティ2「フィードバック参照」では ACT-01・02。spec は「ReleasePlanningPermissions の仕組みに倣う」 | UC の 3 アクターに許し、プロダクトでの役割で絞り込まない。`ReleasePlanningRoleCheck` を依存に加えない | UC 本文を正本とする（優先順位 3）。BUC 制約2「従業員とPOのみ」の対象は収集。`ReleasePlanningPermissions` が判定できるのは PO と開発者だけで、ACT-01・ACT-05 を判定できない。#785 V1・#787 W1・#788 F1 と同じ |
| W2 | 画面が、UC 本文では SCR-024「利用状況ダッシュボード」、UC 複合図では SCR-024「改善アクション管理」 | 画面は作らず、API だけを作る | 画面仕様は正本ではない（優先順位 4）。spec は frontend の変更を禁じている |
| W3 | 状態・計画による絞り込み | 絞り込まず、4 状態すべてと全計画のフィードバックを返す | UC にも spec にも条件がない。基本フロー2 に計画を選ぶ手順がない。#785 V5・#787 W3 と同じ |
| W4 | 関連機能・対応コメント（INF-AD-07 の属性） | 返さない。列も追加しない | #788 F7 で列を作っておらず、書き込む UC もない。spec は Flyway の追加を禁じている |

## 設計判断

- 一覧は `GET /api/v1/release-feedbacks` とし、全計画のフィードバックを返す。基本フロー2 に計画を選ぶ手順がないため（#785・#787 と同じ）。requirementBacklog のフィードバック API `/api/v1/feedbacks` とは衝突しない（F6）
- 詳細は `GET /api/v1/release-plans/{releasePlanId}/feedbacks/{feedbackId}` とし、収集 API（POST）と同じ計画の下のパスにする。別の計画に属するフィードバックは `findByIdAndReleasePlanId` で存在しないものとして 404 にする
- 詳細では計画の存在を先に確かめ（`ReleasePlanLookup.getExisting`）、計画がない場合（"Release plan not found"）とフィードバックがない場合（"Feedback not found"）を 404 の文言で区別する。#785・#787 の判定順に合わせた
- 一覧は作成日時の降順、同じ時刻なら ID の降順にし、毎回同じ順で返す（成功指標・仮説検証の一覧と同じ）
- 応答は既存の `ReleaseFeedbackResponse` を使う。形を変えないため、POST の応答も変わらない
- GET は新しい `ReleaseFeedbackQueryController` に置き、既存のコマンドコントローラーには加えない（`ArchitectureTest` の CQRS 規則）。requirementBacklog の `FeedbackQueryController` と Bean 名が衝突しないよう、ReleaseFeedback で始まる名前にする（F6）
- 参照サービスは `@Transactional(readOnly = true)` のままとし、`ReleasePlanningRoleCheck` もイベントの発行者も依存に加えない
- 既存の `findById` はコマンドコントローラーが応答の読み直しに使っているため残す
- ID は `RequestIds.of` で変換し、数値でない場合は 400 にする。例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた

## 実装内容

- internal: `ReleaseFeedbackQueryController` を追加（パッケージプライベート、GET だけ）。`ReleaseFeedbackQueryService` に `ReleasePlanRepository` の依存と `findAll`・`getByReleasePlanIdAndId` を追加。`ReleaseFeedbackRepository` に `findByIdAndReleasePlanId`・`findAllByOrderByCreatedAtDescIdDesc` を追加。`NotFoundExceptions` に `feedbackOf` を追加。`ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた
- spi: Javadoc だけを直した（T3）。振る舞いの変更はない
- Flyway・frontend・収集（コマンド側）: 変更なし

## 影響範囲

- releaseManagement モジュール内の追加と変更だけ。フィードバックの収集 API、リリース計画・リリースノート・デプロイ・利用状況・成功指標・仮説検証の API の振る舞いは変えていない
- requirementBacklog のフィードバック（クラス・テーブル・API）は変えていない
- 他事業領域の型・テーブルは参照しない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ReleaseFeedbackQueryServiceTest` | small | 一覧はリポジトリの順のまま返すこと、空の一覧、計画に属するフィードバックの取得、計画がないときは 404 でフィードバックを照会しないこと、フィードバックがないときは 404、2 つの 404 の文言の区別、既存の `findById` の維持。依存が 2 つのリポジトリだけであること |
| `ReleaseFeedbackQueryControllerTest` | small | 一覧の順序、全項目（ID は文字列、未入力の分類・重要度は null、作成日時と更新日時）、空の配列、詳細（分類・重要度あり・なし）、404（フィードバック・計画）、400（計画 ID・フィードバック ID それぞれ） |
| `ViewReleaseFeedbackMediumTest` | medium | 実 DB での並び順と、4 状態・計画で絞り込まないこと、一覧と詳細の内容、PO・開発者のいないプロダクトでも参照できること、参照の前後で状態・version・更新日時が変わらず EVT-AD-010 も発行しないこと、別の計画のフィードバックは 404、フィードバック・計画がない場合の 404、数値でない ID の 400 |

## 結果

- small テスト（`./gradlew :backend:test`）: 5519 件、失敗 0、スキップ 1。スキップは既存の `ModulithTest#createModulithsDocumentation`（`@Disabled`）で、今回の変更とは関係しない。`ArchitectureTest`（CQRS 規則を含む）と `ModulithTest#verifyPackageConformity` も通った
- medium テスト（`./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*' --tests 'undecided.agiloom.requirementBacklog.internal.FeedbackMediumTest'`）: releaseManagement 206 件（`ViewReleaseFeedbackMediumTest` 10 件、`CollectFeedbackMediumTest` 12 件を含む）、requirementBacklog の `FeedbackMediumTest` 3 件。失敗 0。コンテキストが起動し、requirementBacklog のフィードバックと Bean 名・パスが衝突しないことも確かめた
- 誤った実装を 3 つ同時に一時的に入れ、テストが失敗することを確かめた（確認後に元へ戻し、`cmp` で戻したことを確かめた）。入れた誤実装は、(A) 一覧を並び順のない `findAll` にする、(B) 詳細を `findById` だけで取得する、(C) 例外ハンドラーの `assignableTypes` から新しいコントローラーを外す、の 3 つ
  - small: サービスのテストで一覧の 2 件（A）と詳細の 2 件（B）、コントローラーテストで 404・400 の 4 件（C）が失敗
  - medium（`ViewReleaseFeedbackMediumTest`）: 10 件中 6 件が失敗。並び順のテスト（A。一覧が `[340, 330, 310, 320]` の順になった）、別の計画のフィードバックを 404 にするテスト（B。200 になった）、存在しないフィードバック・計画の 404 と数値でない ID の 400 の 4 件（C。500 になった）
  - 戻した後に、releaseManagement の small テスト（689 件）と `ViewReleaseFeedbackMediumTest`・`CollectFeedbackMediumTest` を実行し直し、すべて通ることを確かめた

## 未対応・確認事項

- 画面 SCR-024 と、基本フロー1・5 の画面操作は作らない（W2）
- 関連機能・対応コメントは返さない（W4）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
