# Issue #777 UC-AD-004 リリースノートを作成する 実装計画

## 対象

- UC-AD-004「リリースノートを作成する」（AG-06 成果適応、BUC-AD-02、関連アクター ACT-02 PO・ACT-04 開発者）
- 正本: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-004 リリースノートを作成する.md`
- 対象モジュール: backend の `undecided.agiloom.releaseManagement`（#774 で新設、#775 で更新、#776 で参照を追加済み）

## UC の要点

- 前置条件: ログイン済みで、リリース計画（INF-AD-01）が存在すること
- 基本フロー: 変更内容・既知の問題・アップグレード手順を入力して保存し、リリースノート（INF-AD-02）を登録する
- 代替フロー 3a: 必須項目が未入力ならエラー
- 後置条件: INF-AD-02 が登録され、EVT-AD-003「リリースノートが作成された」が発行される
- 制約: 変更内容は必須（制約1）、5000 文字以内（制約2）
- INF-AD-02: 状態はドラフト・公開で、初期状態はドラフト。1 リリースにリリースノートは 1 つ（単一性）。INF-AD-01 とは 1 対 1
- BUC-AD-02 制約2: 作成・更新は PO と開発者だけ

## Tidy First（振る舞いを変えない整理）

1. T1: `ReleasePlan#normalizeDependencies` の処理を、項目名と最大文字数を受け取る汎用の `normalizeOptionalText(value, label, maxLength)` を呼ぶ形にした。メッセージ（"Dependencies must be at most 1000 characters"）は変えていない
2. T2: `requireText` と `normalizeOptionalText` を spi のパッケージプライベートな `ReleaseTextRules` に移し、`ReleasePlan` からは委譲だけにした。リリースノートで同じ規則を使うための整理。例外の型とメッセージは変えていない
3. T3: `PlanReleaseCommandService` と `UpdateReleaseCommandService` の権限がないときの拒否処理を、internal の `ReleasePlanningPermissions.requireProductOwnerOrDeveloper` にまとめた。メッセージ（"Only the product owner or a developer of the product can {操作}: product {ID}"）とコンストラクタは変えていない

T1 と T2 は同じ編集で行った（T1 で取り出した関数を T2 で移す順序の整理を、まとめて適用した）。テストを先に書いたため（新しいテストが未実装の型を参照し、テストのコンパイルが失敗する Red の状態）、整理の直後は本体のコンパイル（`:backend:compileJava`）だけを確かめた。整理で触れた振る舞いは、実装後に既存の `ReleasePlanTest`・`PlanReleaseCommandServiceTest`・`UpdateReleaseCommandServiceTest` と medium テストで確かめた。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| N1 | イベント ID | EVT-AD-003。spec の「EVT-AD-004 相当」は採らない | UC 本文の後置条件・関連イベントは EVT-AD-003。イベント一覧では EVT-AD-004 は UC-AD-005（更新）のイベント |
| N2 | 既知の問題・アップグレード手順の桁数 | どちらも 5000 文字の定数にする | どの資料にも桁数がない。ADR-002 で定数が必要なため、この情報で上限が定まっている唯一の項目（変更内容 5000）に合わせた |
| N3 | リリース名・バージョン（INF-AD-02 では必須） | 列としては持たず、`release_plan_id` でリリース計画から得る。イベントには作成時点の計画の値を入れる | INF-AD-02 の説明は「関連するリリースの名前」で、INF-AD-01 とは 1 対 1。複製すると UC-AD-002 で計画名を変えたときに食い違う |
| N4 | 画面 SCR-022 | 作らない | UC複合図では SCR-022 が「Sprint Retrospective」で UC 本文と食い違う。画面仕様は正本ではない（#776 の V1 と同じ判断） |
| N5 | 終端状態（409） | 計画の状態で作成を制限しない | 作成は ReleasePlan を変更しない。前置条件は計画の存在だけ。2 回目の作成は単一性の違反として 409 にする |

物理モデル（`docs/23 詳細設計書/AG_アジルーム/01 データベース設計/02 テーブルカラム定義/index.md`）には release_notes の定義がないため、列は INF-AD-02 から決めた。

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| 保持方法 | 独立したエンティティ `ReleaseNote`（`undecided_ag.release_notes`）を作り、`release_plan_id` で計画を参照する。ReleasePlan の列にはしない | INF-AD-02 は固有の ID・状態（ドラフト・公開）・公開日時・作成者・作成日時を持つ独立した情報。EVT-AD-003 にも releaseNoteId がある |
| FK | `release_plan_id` に `undecided_ag.releases(id)` への FK を張る | 同じモジュール・同じスキーマ内の参照（AGENTS.md: FK はモジュール内に閉じる）。先例は sprint_scope_changes → tasks |
| 単一性 | 事前の存在確認（409）に加え、一意制約 `uk_release_notes_release_plan` を張り、`saveAndFlush` の一意制約違反を 409（ノート用のメッセージ）に変換する | 事前確認だけでは同時の作成をすり抜ける。既存ハンドラーの `DataIntegrityViolationException` 用メッセージは計画の重複を指すため、サービスの中で変換する（先例: `DecideReviewFeedbackDispositionCommandService`） |
| 判定の順序 | 計画の存在（404）→ 権限（403）→ 単一性（409） | 既存の更新と同じ。権限のない操作者にリリースノートの有無を明かさない |
| 権限 | 保存済みの計画のプロダクトで `ReleasePlanningRoleCheck.isProductOwnerOrDeveloper` を判定する | BUC-AD-02 制約2・関連アクター ACT-02・ACT-04。既存のポートで要件を満たせる |
| API | `POST /api/v1/release-plans/{releasePlanId}/release-note`。201 とドラフトのリリースノートを返す | 計画とノートは 1 対 1 のため単数形。既存の計画のパスの下に置く |
| コントローラー・例外処理 | 新しい `ReleaseNoteCommandController` を作り、既存の `ReleasePlanExceptionHandler` の `assignableTypes` に追加する | リソースが異なるためコントローラーは分ける。400・404・403・409 の変換は既存のハンドラーと同じ |
| 任意項目 | 空白だけなら未入力として null で保存する | 既存の依存関係（INF-AD-01）と同じ扱い |

## 実装内容

- spi: `ReleaseNote`（エンティティ）、`ReleaseNoteStatus`（DRAFT・PUBLISHED）、`ReleaseNoteCreated`（EVT-AD-003）、`ReleaseTextRules`（Tidy T1・T2）。`ReleasePlan`（T1・T2）、`ReleasePlanningRoleCheck`（Javadoc）
- internal: `CreateReleaseNoteCommand`、`CreateReleaseNoteRequest`、`CreateReleaseNoteCommandService`、`ReleaseNoteRepository`、`ReleaseNoteQueryService`、`ReleaseNoteCommandController`、`ReleaseNoteResponse`、`ReleasePlanningPermissions`（Tidy T3）。`PlanReleaseCommandService`・`UpdateReleaseCommandService`（T3）、`ReleasePlanExceptionHandler`（assignableTypes と Javadoc）、`ReleasePlanPermissionDeniedException`（Javadoc）
- Flyway: `backend/src/main/resources/db/migration/ag/V20261214100000__add_release_notes_table.sql`

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ReleaseNoteTest` | small | ドラフト・公開日時なしで作成すること、任意項目の正規化、変更内容の必須と最大文字数の境界値 |
| `ReleaseNoteStatusTest` | small | コード値とラベル |
| `CreateReleaseNoteCommandServiceTest` | small | 判定の順序（404 → 403 → 409）、保存とイベント発行の順序と値、一意制約違反の 409 への変換 |
| `ReleaseNoteCommandControllerTest` | small | 201 の応答、入力エラー・数値でない ID の 400、404・403・409 の RFC 9457 応答 |
| `ReleaseNoteMigrationTest` | small | スクリプトのバージョン・列・CHECK・UNIQUE・FK・桁数が定数と一致すること |
| `CreateReleaseNoteMediumTest` | medium | API から DB の行・イベントの受信まで、PO・開発者・SM・チーム外、404、2 回目の作成の 409、一意制約による拒否 |

## 未対応・確認事項

- SCR-022 画面（frontend）は作っていない（N4）
- api-gateway は `/api/v1/**` を通していない（既存のリリース API すべてに共通、#776 の計画書に記録済み）
- ドラフトから公開への遷移と公開日時の設定は UC-AD-005 の範囲
