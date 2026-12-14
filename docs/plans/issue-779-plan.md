# Issue #779 UC-AD-006 リリースノートを参照する 実装計画

## 対象

- UC-AD-006「リリースノートを参照する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-02）
- 説明: 過去のリリースノートを確認する
- 関連アクター: ACT-01 従業員・ACT-02 PO・ACT-04 開発者・ACT-05 トラッキング担当
- 前置条件: ログイン済みであること、リリースノート（INF-AD-02）が存在すること
- 基本フロー: 1. リリース計画画面（SCR-022）にアクセスする → 2. リリースノートの一覧を表示する → 3. リリースノートを選択する → 4. リリースノートの詳細を表示する → 5. 内容を確認する
- 代替フロー・関連イベント: なし
- 後置条件: リリースノートの詳細がユーザーに表示される
- 制約1: 表示権限 — ログインユーザーは参照権限を持つこと

## 前提

- 仕様: `spec779-task.md`
- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-006 リリースノートを参照する.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-02 リリースノート_情報属性一覧.md`
- #776（リリースの参照）・#777（リリースノートの作成）・#778（リリースノートの更新）の決定を引き継ぐ（`docs/plans/issue-776-plan.md`、`docs/plans/issue-777-plan.md`、`docs/plans/issue-778-plan.md`）

## 既存のクエリ側との差分

| 基本フロー | 既存 | 今回 |
|------------|------|------|
| 2. 一覧を表示する | なし（`ReleaseNoteQueryService` は作成・更新の応答の読み直しに使う ID 指定の `findById` だけ） | `GET /api/v1/release-notes` を追加する |
| 3・4. 選択して詳細を表示する | なし（リリースノートの API は POST・PUT だけ） | `GET /api/v1/release-plans/{releasePlanId}/release-note` を追加する |

## Tidy First（振る舞いを変えない整理）

1. T1: `ReleasePlanResponse` と `ReleaseNoteResponse` に同じ実装で重複していた private の `idString` を、internal のパッケージプライベートなクラス `ResponseIds.of` にまとめた。新しい参照用の応答 record が 3 つ目の利用者になる。返す文字列は変えていない
2. T2: `ReleaseNoteRepository#findByReleasePlanId` の Javadoc を、UC-AD-005 の更新対象と UC-AD-006 の詳細の参照対象の両方を表す文言にした
3. T3: `ReleasePlanExceptionHandler` のクラスの Javadoc と `handleEntityNotFound` の Javadoc を、リリースノートの参照（UC-AD-006）を含む文言にした

テストを先に書いたため（新しいテストが未実装の型とメソッドを参照し、テストのコンパイルが失敗する Red の状態）、整理の直後は新しいテスト 3 ファイルを作業ツリーの外へ一時的に退避し、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` で既存の small テスト（223 件）がすべて通ることを確かめてから、テストを元に戻した。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| V1 | 参照できるアクターが、UC では ACT-01・02・04・05、BUC-AD-02 のアクティビティ3「リリースノート参照」では ACT-02・04 | 4 アクターすべてに許し、プロダクトでの役割で絞り込まない | UC 本文が正本で、spec も 4 アクターを明記している。BUC-AD-02 の制約2 で PO・開発者に限るのは作成・更新だけ。#776 と同じ判断 |
| V2 | spec の「ReleasePlanningRoleCheck / ReleasePlanningPermissions の仕組みに合わせる」と「UC の 4 アクターを満たす」が両立しない | 参照では `ReleasePlanningRoleCheck` も `ReleasePlanningPermissions` も使わない。ログインの判定は API Gateway に任せる | `ReleasePlanningRoleCheck` は PO・開発者だけを許すため、ACT-01・ACT-05 が拒否される。アクターの充足を優先する。#776 の先例と、AGENTS.md の認証・認可の方針に合わせる |
| V3 | SCR-022 が、UC では「リリース計画」画面、UC複合図では「Sprint Retrospective」 | UC 本文を正とする。画面は今回作らず、backend の API だけを作る | 画面仕様は正本ではない。#776・#778 と同じ判断 |
| V4 | リリース名・バージョンは INF-AD-02 で必須の属性だが、release_notes の列としては持っていない（#777 N3） | 参照の応答には、対象のリリース計画の名前と対象バージョンを含める | 項目辞書が必須と定めている。取得方法は #777 N3（release_plan_id でリリース計画から得る）に従う |
| V5 | 状態（ドラフト・公開）で表示を絞るか | 絞らず、両方を返す | UC・BUC・spec のどれにも条件がない |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| 一覧の API | `GET /api/v1/release-notes`。全件を配列で返す。0 件なら 200 と `[]` | 基本フロー2 にプロダクトや計画を選ぶ手順がない。#776 の `GET /api/v1/release-plans` と同じ形 |
| 詳細の API | `GET /api/v1/release-plans/{releasePlanId}/release-note`。計画がなければ 404、計画はあってもリリースノートがなければ 404、数値でない ID は 400（いずれも RFC 9457） | 計画とリリースノートは 1 対 1 で、作成（POST）・更新（PUT）と同じリソースの位置にする。`/release-notes/{id}` を別に作ると同じリソースの位置が 2 つになる（#778 の判断） |
| 絞り込み・ページング | 設けない | UC にも spec にも記述がない |
| 並び順 | 作成日時の降順、同じ時刻なら ID の降順 | UC に指定がない。#776 の先例（`ReleasePlanRepository#findAllByOrderByCreatedAtDescIdDesc`）に合わせ、毎回同じ順にする |
| 応答 | 参照専用の `ReleaseNoteViewResponse` を新しく作り、リリース名（`releaseName`）とバージョン（`targetVersion`）を含める | 既存の `ReleaseNoteResponse` は作成・更新の応答で、変えると既存の API の契約が変わる |
| 計画の取得 | 一覧では、ノートの取得 1 回と `ReleasePlanRepository#findAllById` の 1 回にまとめる | ノートごとに計画を取得すると、取得がノートの件数分増える |
| 計画が見つからないノート | データの不整合として失敗させる（`NullPointerException`、500） | release_notes.release_plan_id は releases への FK を持つため起こらない。409 の `IllegalStateException` にはしない。計画のないノートを黙って返したり外したりしない |
| 参照権限 | プロダクトでの役割で絞り込まない（V1・V2） | UC の関連アクター 4 つを満たす |
| 読み取り専用 | `ReleaseNoteQueryService` は `@Transactional(readOnly = true)` で、イベントの発行者を持たない | 参照系ユースケースで、関連イベントは「-」。spec「参照系のため新規イベントは原則不要」 |
| CQRS | クエリ専用の `ReleaseNoteQueryController` を新しく作る | `ArchitectureTest` の CQRS の規則で、Query と Command を同じ RestController に置けない |
| 永続化 | Flyway マイグレーションは追加しない | 参照に必要な列は `V20261214100000__add_release_notes_table.sql` にすべてある |

## 実装内容

- internal（すべてパッケージプライベート）
  - 新規: `ResponseIds`（Tidy T1）、`ReleaseNoteView`（ノートと計画の組）、`ReleaseNoteViewResponse`（参照の応答）、`ReleaseNoteQueryController`（一覧と詳細の GET）
  - 変更: `ReleaseNoteRepository`（`findAllByOrderByCreatedAtDescIdDesc`、Tidy T2）、`ReleaseNoteQueryService`（`ReleasePlanRepository` を注入し、`findAll` と `getByReleasePlanId` を追加。既存の `findById` は残す）、`ReleasePlanExceptionHandler`（`assignableTypes` に `ReleaseNoteQueryController` を追加、Tidy T3）、`ReleasePlanResponse`・`ReleaseNoteResponse`（Tidy T1）

## 影響範囲

- 新しい API: `GET /api/v1/release-notes`、`GET /api/v1/release-plans/{releasePlanId}/release-note`
- 変えない API: リリースノートの POST・PUT（`ReleaseNoteResponse`）、リリース計画の API
- 他のモジュールへの新しい依存、新しいイベント、DB の変更はない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ReleaseNoteQueryServiceTest`（新規） | small | 一覧がリポジトリの順のまま返ること、各ノートが自分の計画と組になること（計画を逆の順で返すスタブ）、0 件、詳細の成功、計画がない場合とノートがない場合の 404、既存の `findById` |
| `ReleaseNoteQueryControllerTest`（新規） | small | 一覧と詳細の 200（ID が文字列、リリース名・バージョン、任意項目が null）、空の配列、404 の 2 つの場合（problem+json）、数値でない ID の 400 とサービスを呼ばないこと |
| `ViewReleaseNoteMediumTest`（新規。`@Tag("medium")`、`@Import(TestcontainersConfiguration.class)`） | medium | 実 DB で、PO も開発者もいないプロダクトの計画のノートが、操作者を指定せずに 200 になること。一覧の順序（作成日時と ID の大小を逆にした行）と内容、公開済みのノートを含むこと、詳細で指定した計画のノートだけを返すこと、404 の 2 つの場合、400 |

アサーションは AssertJ だけを使う。検証コマンドは `./gradlew :backend:test` と `./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*'`。

## 未対応・確認事項

- SCR-022 の画面（frontend）は作っていない（V3）
- api-gateway は `/api/v1/**` を通していない（既存のリリース API すべてに共通する未対応事項）
