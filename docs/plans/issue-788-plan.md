# Issue #788 UC-AD-015 フィードバックを収集する 実装計画

## 対象

- UC-AD-015「フィードバックを収集する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-07 フィードバックの収集）
- 説明: リリース後の利用者からのフィードバックを収集する
- 関連アクター: ACT-01（従業員）、ACT-02（プロダクトオーナー）
- 前置条件: ユーザーがシステムにログインしていること
- 基本フロー: 1. 利用状況ダッシュボード（SCR-024）にアクセスする → 2. 「フィードバックを収集」を押す → 3. 内容、分類、評価を入力する → 4. 入力を保存する → 5. フィードバック（INF-AD-07）を登録する → 6. 登録完了メッセージを表示する
- 代替フロー 3a: 必須項目が未入力ならエラーメッセージを表示する
- 後置条件: フィードバック（INF-AD-07）を登録し、EVT-AD-010「フィードバックが収集された」を発行する
- 制約1: 内容は必須。制約2: 内容は 2000 文字以内

## 前提

- 仕様: `spec788-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-015 フィードバックを収集する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-07 フィードバックの収集.md`（ACT-01 の役割は「フィードバックを提供」。制約2「フィードバックの収集は従業員とPOのみ可能」）
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-07 フィードバック_情報属性一覧.md`（必須は ID・利用者名・内容・状態・作成日時。任意は分類・重要度・関連機能・対応コメント・更新日時。状態は新規→対応中→完了／保留。INF-AD-01 リリース計画と多対1）
- EVT（正本ではない）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.イベント/EVT-AD-010 フィードバックが収集された_イベント属性一覧.md`
- `2_RDRASpec/物理データモデル.md`・`2_RDRASpec/項目辞書.md` には AD 系の定義がないため、INF-AD-07 の情報属性一覧から列を決めた

## Tidy First（振る舞いを変えない整理）

1. T1: `spi/ReleaseTextRules` にカテゴリーのコード値の形式 `CATEGORY_CODE_PATTERN`（`^[A-Z_]+$`）を置き、`ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_PATTERN` をこの定数の参照にした（コンパイル時定数のままなので `@Pattern` から使い続けられる）
2. T2: コード値の形式の検査を `ReleaseTextRules.requireCategoryCode` に移し、`ReleaseSuccessMetric.validateMeasurementFrequency` から呼ぶようにした。メッセージ（"Measurement frequency must consist of uppercase letters and underscores"）は変えていない
3. T3: `internal/ReleasePlanExceptionHandler.handleIllegalArgument` の Javadoc を「ドメインの入力規則に反する入力（空白、最大文字数の超過、コード値の形式など）」に一般化した。測定頻度の形式違反がすでにこの経路を通っているため、現状に合わせた

整理の間は新しいテスト 6 ファイルを作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が成功（621 件、失敗 0）することを確かめてから戻した。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型がないことだけを理由に失敗する（Red。エラー 82 件。見つからないシンボルは `Feedback`・`FeedbackStatus`・`FeedbackCollected`・`CollectFeedbackCommand`・`CollectFeedbackCommandService`・`ReleaseFeedbackRepository`・`ReleaseFeedbackQueryService`・`ReleaseFeedbackCommandController` だけ）ことを確かめた
- 実装後の結果は「テスト結果」に書く

## RDRA 資料間の食い違いと解決

spec788-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性・制約の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| F1 | spec は「ACT-01／ACT-02 のロールチェックを ReleasePlanningPermissions／ReleasePlanningRoleCheck に倣って追加する」としているが、ACT-01 従業員は「システムの基本利用者」で、BUC では「フィードバックを提供」する役割 | プロダクトでの役割による判定はしない。ログインの判定は API Gateway に任せ、操作者の ID も受け取らない | `ReleasePlanningRoleCheck` が判定できるのは PO と開発者だけ。どの役割で判定しても、チームに属さない従業員（ACT-01）が拒否され、UC の関連アクターと矛盾する。releaseManagement には従業員かどうかを判定する手段がない。INF-AD-07・EVT-AD-010 にも作成者の属性がない。#782 W3、#785 V1、#787 W1 と同じ判断 |
| F2 | 利用者名は項目辞書で必須だが、UC の入力項目にない | 必須とし、255 文字以内にする | 項目辞書が必須とし、UC はそれに反していない。桁数は資料に定めがないため EVT-AD-010 に合わせた（#783 R3・R4 と同じ） |
| F3 | UC の「評価」に当たる属性が項目辞書にない | 重要度（`importance`）として受け取る | フィールドの正本は項目辞書で、評価に当たる属性は重要度だけ |
| F4 | 初期状態 | 新規（`NEW`）。状態は `NEW`・`IN_PROGRESS`・`COMPLETED`・`ON_HOLD` の 4 値とし、DB の CHECK も 4 値にする | 項目辞書が初期状態の正本（新規の遷移元は「-」）。spec の `COLLECTED` は UC 定義に初期状態がない場合の代わり |
| F5 | 分類・重要度の型（項目辞書では Enum） | 任意のカテゴリーのコード値（英大文字とアンダースコア、50 文字以内）。空文字・空白だけなら未入力として null にする。CHECK もマスタも作らない | 処理の分岐に使わないため ADR-004 のカテゴリーに当たる。#783 R5 と同じ |
| F6 | requirementBacklog に `spi.Feedback`（@Entity）・`FeedbackRepository`・`FeedbackQueryService`・`FeedbackCommandController`、テーブル `undecided_ag.feedbacks`、`/api/v1/feedbacks` がすでにある | spi のクラス名は spec のとおり `Feedback`・`FeedbackStatus`・`FeedbackCollected` にし、`@Entity(name = "ReleaseFeedback")` を付ける。テーブルは `undecided_ag.release_feedbacks`、internal の Bean は `ReleaseFeedback…` で始まる名前、パスは `/api/v1/release-plans/{releasePlanId}/feedbacks`。マイグレーションのファイル名は spec のとおり `V20261219100000__add_feedbacks_table.sql` | JPA のエンティティ名、Spring の Bean 名、テーブル名、API のパスの衝突を避けるため（#786 H11 と同じ） |
| F7 | 関連機能・対応コメント（任意） | 作らない | 書き込む UC がない（#783 R8、#786 H6 と同じ） |
| F8 | 同一性（利用者名・内容・作成日時が同じなら同じフィードバック） | 一意制約も 409 も作らない | 作成日時はサーバーが登録ごとに付けるため、別の登録は定義上別のフィードバックになる。内容は最大 2000 文字で、一意索引のキーとしても大きすぎる |
| F9 | 画面（UC 本文は「利用状況ダッシュボード」、UC 複合図は SCR-024「改善アクション管理」） | 画面は作らず、API だけを作る | 画面仕様は正本ではない。spec は frontend の変更を禁じている |
| F10 | 更新日時（項目辞書では任意） | NOT NULL にし、登録時は作成日時と同じ値を入れる | #783 R11、#786 H9 と同じ |

## 設計判断

- API は `POST /api/v1/release-plans/{releasePlanId}/feedbacks`。本文は `{userName, content, category?, importance?}`。201 で登録したフィードバックを返し、ID は文字列にする
- 判定順は計画の存在（404）→ ドメインの入力規則（400）。Bean Validation の 400 はその前に返る
- 保存は `save`。一意制約がないため（F8）、保存時に flush して違反を検出する必要がない
- 保存の後に `FeedbackCollected`（feedbackId・releasePlanId・userName・content・category・importance・createdAt）を 1 回だけ発行する。releasePlanId は受信側が計画を特定できるように加えた
- 分類・重要度の Request の形式は `ReleaseTextRules.OPTIONAL_CATEGORY_CODE_PATTERN`（コード値、または `String#isBlank` と同じ空白の定義での空文字・空白だけ）とし、空白はドメインで null に正規化する。コード値の部分は T1 の `CATEGORY_CODE_PATTERN` と同じ定義から組み立てる
- 例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に `ReleaseFeedbackCommandController` を加えた
- コントローラーは POST だけを持つ（`ArchitectureTest` の CQRS 規則）。参照（UC-AD-016）は作らない

## 実装内容

- spi: `Feedback`（`@Entity(name = "ReleaseFeedback")`、`collect`、桁数の定数）、`FeedbackStatus`、`FeedbackCollected` を追加。`ReleaseTextRules` に `CATEGORY_CODE_PATTERN`・`OPTIONAL_CATEGORY_CODE_PATTERN`・`requireCategoryCode`・`normalizeOptionalCategoryCode` を追加し、`ReleaseSuccessMetric` から使うようにした（T1・T2）
- internal: `CollectFeedbackRequest`・`CollectFeedbackCommand`・`CollectFeedbackCommandService`・`ReleaseFeedbackRepository`・`ReleaseFeedbackQueryService`・`ReleaseFeedbackResponse`・`ReleaseFeedbackCommandController` を追加。`ReleasePlanExceptionHandler` の `assignableTypes` と Javadoc（T3）を変更
- Flyway: `backend/src/main/resources/db/migration/ag/V20261219100000__add_feedbacks_table.sql`（`undecided_ag.release_feedbacks`。releases への FK、status の CHECK 4 値、分類・重要度は CHECK なし）

## 影響範囲

- releaseManagement モジュール内の追加と変更だけ。既存のリリース管理 API の振る舞いは変えていない（測定頻度の検査は同じメッセージのまま `ReleaseTextRules` に移した）
- requirementBacklog の Feedback（クラス・テーブル・API）は変えていない
- 他事業領域の型・テーブルは参照しない。frontend・api-gateway は変えていない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `FeedbackStatusTest` | small | 状態のコード値 4 つと日本語ラベル |
| `FeedbackTest` | small | `collect` の値・初期状態 NEW・作成日時と更新日時、必須項目の空白、null 引数、文字数の境界（内容 2000、利用者名 255、分類・重要度 50）、空白の分類・重要度を null にすること、コード値の形式 |
| `CollectFeedbackCommandServiceTest` | small | 保存する値、保存の後に 1 回だけ発行すること、イベントの属性、404 の判定順、拒否したときに保存も発行もしないこと |
| `ReleaseFeedbackCommandControllerTest` | small | 201 の応答、コマンドへの受け渡し、400（必須・最大長・形式・ID・壊れた JSON）、404、problem+json |
| `ReleaseFeedbackMigrationTest` | small | ファイル名とバージョン、FK、列定義と定数の一致、status の CHECK 4 値、範囲外の列がないこと、既存の feedbacks を変更しないこと |
| `CollectFeedbackMediumTest` | medium | 実 DB の行、イベントの受信、チームを持たないプロダクトの計画でも 201、任意項目の NULL、2000 文字の境界、同じ内容を 2 回登録できること、400、404 |

## テスト結果

- small: `./gradlew :backend:test --rerun` が成功（5503 件、失敗 0、スキップ 1。スキップは既存の `ModulithTest` の `@Disabled`）。新しい small テストは 52 件（`FeedbackStatusTest` 2、`FeedbackTest` 13、`CollectFeedbackCommandServiceTest` 11、`ReleaseFeedbackCommandControllerTest` 15、`ReleaseFeedbackMigrationTest` 11）。`ModulithTest`・`ArchitectureTest` も通った
- medium: `./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*' -PmediumMaxParallelForks=6` が成功（18 クラス 196 件、失敗 0。`CollectFeedbackMediumTest` 12 件を含む）。requirementBacklog の `FeedbackMediumTest`（3 件）も通り、既存のフィードバックと共存できることを確かめた
- 誤った実装を同時に一時的に入れ、テストが失敗することを確かめた（確認後に元へ戻し、`cmp` で同じ内容であることを確かめた）。入れた誤実装は、(A) 例外ハンドラーの `assignableTypes` から新しいコントローラーを外す、(B) 初期状態を対応中にする、(C) 内容の上限を 1000 にする、(D) イベントを保存の前に発行する、(F) 分類の Request の形式を空白を許さない `^[A-Z_]+$` にする、の 5 つ
  - small: コントローラーテストで problem+json・例外変換の 9 件（A）、状態の 4 件（B、Entity・サービス・コントローラー）、上限の 2 件（C、`contentMaxLengthShouldBe2000` とマイグレーションの列定義）、InOrder の 1 件（D）、空白の分類を 201 にする 1 件（F）が失敗
  - medium（`CollectFeedbackMediumTest`）: 12 件中 4 件が失敗。404・数値でない ID の 400 が 500 になる 2 件（A）、状態が NEW でない 1 件（B）、空白の分類が 400 になる 1 件（F）。C は medium の境界値が定数から組み立てられるため medium では検出されず、small で検出される
  - 役割の判定を入れる誤実装は、コマンドに操作者の ID がないため入れていない。役割を判定しないこと（F1）は、チームを持たないプロダクトの計画で 201 になる medium テストで確かめている
- medium の実行メモ: `--tests '*CollectFeedbackMediumTest'` のようにクラス名だけのパターンで実行すると、`forkEvery = 1` のため全テストクラスに JVM を起動して 20 分を超えた。完全修飾名かパッケージのパターンで実行すると数十秒〜数分で終わる

## 未対応・確認事項

- 画面 SCR-024 と、基本フロー1・2・6 の画面操作は作らない（F9）
- 関連機能・対応コメント、新規以外の状態への遷移は作らない（F7。収集の UC は登録だけを行う）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
