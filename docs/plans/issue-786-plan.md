# Issue #786 UC-AD-013 仮説を検証する 実装計画

## 対象

- UC-AD-013「仮説を検証する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-06 仮説検証の管理）
- 説明: 仮説、期待結果、検証結果を記録する
- 関連アクター: ACT-02（プロダクトオーナー）、ACT-04（開発者）
- 前置条件: ログイン済みであること
- 基本フロー: 1. SCR-025 にアクセスする → 2.「仮説を検証」を押す → 3. 仮説・期待結果・検証結果を入力する → 4. 保存する → 5. INF-AD-06 を登録する → 6. 登録完了メッセージを表示する
- 代替フロー 3a: 必須項目が未入力の場合はエラーメッセージを表示する
- 後置条件: INF-AD-06 を登録し、EVT-AD-009「仮説が検証された」を発行する
- 制約1: 仮説と期待結果は必須。制約2: 仮説は 1000 文字以内

## 前提

- 仕様: `spec786-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-013 仮説を検証する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-06 仮説検証の管理.md`（制約1: 仮説と期待結果は必須、制約2: 仮説検証の記録は PO と開発者のみ）
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-06 仮説検証_情報属性一覧.md`
  - 必須: ID、仮説名、仮説内容、期待結果、状態（検証中・検証完了）、作成者、作成日時。任意: 検証結果、検証方法、検証期間開始・終了、更新日時
  - 同一性: 仮説名が同じなら同じ仮説検証。状態遷移: 検証中（遷移元「-」）→ 検証完了（遷移先「-」）、どちらのトリガーも UC-AD-013
  - INF-AD-01 リリース計画と多対1。文字数の定めはない
- UC 複合図: `03.システム境界/UC-AD-013 仮説を検証する/UC複合図.md`（INF-AD-06 の操作は「作成」）
- EVT-AD-009 属性一覧（正本ではない）: 仮説名 255、仮説内容 2000、期待結果 1000、検証結果 2000（任意）
- このワークツリーは #785（UC-AD-012）の上に積まれている。#783 の R1〜R12 などの先例を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. T1: `ReleasePlanExceptionHandler` の 404・403・409 のハンドラーの Javadoc が、対象の UC と操作を列挙していた（UC を足すたびに書き足す必要があった）。例外の種類による一般的な説明にし、どの対象・役割・規則で拒否するかは各サービスとドメインに書くことにした
2. T2: `ReleasePlanningPermissions` のクラスの Javadoc が、操作ごとに求める役割を列挙していた。「求める役割は各メソッドに、どの操作にどのメソッドを使うかは呼び出し側のサービスに書く」にした
3. T3: `ReleasePlanExceptionHandler` の 400（`MethodArgumentNotValidException`）のハンドラーの Javadoc が、UC-AD-001・002・005 の代替フローだけを挙げていた。「リクエストの検証エラー（必須項目の未入力・空白、最大文字数の超過など）」と一般的な説明にした

いずれも Javadoc だけの変更。`releaseManagement/package-info.java` には INF-AD-06 と合わない記述がなかったため、計画で候補にしていた T3 の代わりに上の 3 件目を行った。整理の間は新しいテスト 6 ファイルを作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が BUILD SUCCESSFUL（515 件、失敗 0）になることを確かめてから戻した（退避前と同じ内容であることを `cmp` で確かめた）。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型がないことだけを理由に失敗する（Red。エラー 95 件）ことを確かめた。足りなかったのは `HypothesisVerification`、`HypothesisVerificationStatus`、`HypothesisVerified`、`HypothesisVerificationRepository`、`HypothesisVerificationQueryService`、`HypothesisVerificationCommandController`、`VerifyHypothesisCommand`、`VerifyHypothesisCommandService`
- 実装後、small テスト（`./gradlew :backend:test`、5436 件、失敗 0）と、releaseManagement の medium テスト（`./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*'`、174 件、失敗 0。うち `VerifyHypothesisMediumTest` 16 件）が通ることを確かめた
- 誤った実装を一時的に入れ、テストが失敗することも確かめた（確認後に元へ戻した）
  - 例外ハンドラーの `assignableTypes` から新しいコントローラーを外す → コントローラーテスト 18 件のうち 12 件が失敗
  - 権限を `requireProductOwner`（PO だけ）にする → サービステストが失敗
  - 重複の確認を権限の確認より先にする → 判定順のサービステスト 2 件が失敗
  - 仮説内容の上限を EVT の 2000 にする → Entity とマイグレーションのテスト 2 件が失敗
  - 検証結果があっても状態を検証中のままにする → Entity とサービスのテスト 3 件が失敗
- マイグレーションは、使い捨ての PostgreSQL 17.0 に ag フォルダのスクリプトを順に流し、`hypothesis_verifications` が FK・CHECK（2 値）・一意制約付きで作られることも確かめた

## RDRA 資料間の食い違いと解決

spec786-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| H1 | UC の「仮説」は、項目辞書の仮説名と仮説内容のどちらか | 仮説内容とし、必須・1000 文字以内にする（EVT の 2000 は採らない） | 仮説内容は「仮説の詳細な内容」で、利用者が入力する仮説そのもの。UC 本文の明示制約は EVT より優先する |
| H2 | 仮説名の文字数（定めがあるのは EVT だけ） | 255 | #783 R4 と同じく EVT に合わせる |
| H3 | 期待結果と検証結果の文字数 | 期待結果は 1000、検証結果は 2000 | EVT に合わせる（#783 R4 と同じ） |
| H4 | 状態と遷移 | 検証中（`IN_PROGRESS`）で作り、検証結果が入力されていれば同じ処理の中で検証完了（`COMPLETED`）へ遷移させてから保存する。検証完了は終端状態とし、CHECK で 2 値に固定する。検証結果が空白だけなら未入力として扱う | 初期状態は項目辞書が正本。どちらの遷移のトリガーも UC-AD-013。#782 W5 と同じ形 |
| H5 | 同一性の範囲 | 計画ごとに一意にする（`UNIQUE (release_plan_id, hypothesis_name)`）。事前に確かめて 409 を返し、同時の登録で一意制約に違反した場合も 409 にする | #783 R6 と同じ。全体で一意にすると、次のリリースで同じ仮説名を使えなくなる |
| H6 | 検証方法・検証期間開始・検証期間終了（任意で、UC の入力にない） | 作らない | #783 R8 と同じ。書き込む UC がない |
| H7 | 画面 SCR-025 と登録完了メッセージ（基本フロー1・2・6） | 作らず、API だけを作る | 画面仕様は正本ではない（#783 R7） |
| H8 | 作成者の型 | `created_by BIGINT`（従業員の Snowflake ID）。操作者は本文の `actorEmployeeId` で受け取る | #783 R10 と同じ |
| H9 | 更新日時（項目辞書では任意） | NOT NULL にし、登録時は作成日時と同じ値を入れる | #783 R11 と同じ |
| H10 | 保存済みの検証中の仮説検証を、後から検証完了にする手段 | 作らない（登録だけを作る） | UC 複合図の操作は「作成」だけで、更新の UC はない |
| H11 | AG-01 との名前の衝突 | クラス名は `HypothesisVerification…`、テーブルは `undecided_ag.hypothesis_verifications`、パスは `/api/v1/release-plans/{releasePlanId}/hypothesis-verifications` | AG-01 に `productDiscovery.spi.Hypothesis`、`hypotheses` テーブル、`/api/v1/hypotheses` がある |

## 設計判断

- 処理の順序は、計画の存在（404）→ 権限（403、PO または開発者。既存の `ReleasePlanningPermissions.requireProductOwnerOrDeveloper` を使う）→ 同一性（409）→ 記録 → `saveAndFlush` → EVT-AD-009 の発行。権限のない操作者に同じ仮説名の有無を明かさない。成功指標の定義（UC-AD-010）と同じ形
- 権限の判定には保存済みの計画のプロダクトを使う。ポート（`ReleasePlanningRoleCheck`）と productDiscovery 側の実装は変えない
- 同時の登録による一意制約違反（`DataIntegrityViolationException`）は、サービスで `IllegalStateException` に変換して 409 にし、DB のメッセージを応答に含めない
- イベントは保存した値（ID・計画 ID・仮説名・仮説内容・期待結果・検証結果・状態・作成者・作成日時）を持つ
- コントローラーは POST だけを持ち、保存した行を `HypothesisVerificationQueryService.findById` で読み直して 201 で返す（`ArchitectureTest` の CQRS 規則と、POST は `ResponseEntity` を返す規則に従う）
- 日時は `LocalDateTime.now(clock)` で取る。ID は `RequestIds.of` で変換し、数値でなければ 400 にする
- 例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた

## 実装内容

- spi: `HypothesisVerification`（Entity、定数、`record`）、`HypothesisVerificationStatus`、`HypothesisVerified`（EVT-AD-009）を追加
- internal: `VerifyHypothesisRequest`、`VerifyHypothesisCommand`、`VerifyHypothesisCommandService`、`HypothesisVerificationRepository`、`HypothesisVerificationQueryService`、`HypothesisVerificationResponse`、`HypothesisVerificationCommandController` を追加（すべてパッケージプライベート）。`ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた。`ReleasePlanExceptionHandler` と `ReleasePlanningPermissions` の Javadoc を整理した（Tidy First）
- Flyway: `backend/src/main/resources/db/migration/ag/V20261218100000__add_hypothesis_verifications_table.sql`

## 影響範囲

- releaseManagement モジュール内の追加と、例外ハンドラーの配線だけ。リリース計画・リリースノート・デプロイ・利用状況・成功指標の API の振る舞いは変えていない
- AG-01 の仮説（クラス・テーブル・API）は変えていない
- 他事業領域の型・テーブルは参照しない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `HypothesisVerificationStatusTest` | small | コード値の 2 値、日本語ラベル |
| `HypothesisVerificationTest` | small | 検証結果の有無による状態（空白は未入力）、必須項目の空白と null、仮説内容の上限が 1000 であることと 1000/1001 の境界、他の項目の境界 |
| `VerifyHypothesisCommandServiceTest` | small | 判定順（404 → 403 → 409）、PO または開発者での判定、保存内容（Clock の時刻、作成者）、保存の後に 1 回だけ発行するイベントとその値、一意制約違反の 409 への変換、拒否した場合に保存も発行もしないこと |
| `HypothesisVerificationCommandControllerTest` | small | 201 の応答（ID は文字列、状態はコード値）、コマンドへの受け渡し、検証結果の省略・null、必須項目の 400（項目名）、最大文字数の 400、数値でない ID の 400、404・403・409 の problem+json |
| `HypothesisVerificationMigrationTest` | small | バージョン、releases への FK、計画と仮説名の一意制約、列定義と定数の一致、状態の CHECK、範囲外の列がないこと、`hypotheses` を変更しないこと |
| `VerifyHypothesisMediumTest` | medium | 実 DB と実際の権限判定（PO・開発者は 201、SM・チーム外は 403）、行の内容、検証結果の空白、イベントの受信、1000 文字の境界、別の計画なら同じ仮説名で 201、同じ計画なら 409、一意制約、404、数値でない ID の 400 |

## 未対応・確認事項

- 画面 SCR-025 と、基本フロー1・2・6 の画面操作は作らない（H7）
- 検証方法・検証期間は作らない（H6）
- 保存済みの検証中の仮説検証を後から検証完了へ更新する機能は作らない（H10）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
