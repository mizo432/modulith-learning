# Issue #774 UC-AD-001 リリースを計画する 実装計画

## 対象

- UC-AD-001「リリースを計画する」（RDRA: AG-06 成果適応の AD 系、アクター ACT-02 PO・ACT-04 開発チーム）
- リリース対象（リリース名・対象バージョン）・計画日付・依存関係を入力して保存し、リリース計画（INF-AD-01）を登録する
- 後置条件: リリース計画が登録され、EVT-AD-001「リリースが計画された」を発行する

## 前提

- 仕様: `spec774-task.md`
- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-001 リリースを計画する.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-01 リリース計画_情報属性一覧.md`。項目・型・必須は定義されているが、桁数の定義はない
- 物理モデル: `docs/23 詳細設計書/AG_アジルーム/01 データベース設計/02 テーブルカラム定義/index.md`（23. releases）
- 補助資料（正本ではない）: EVT-AD-001 の属性一覧、ステートマシン図（Release Plan）
- `2_RDRASpec/項目辞書.md` と `2_RDRASpec/物理データモデル.md` は AG-01 だけが対象で、AD 系の定義はない。共通ルール（最大長は文字数で数える、任意項目は NULL、区分値は enum のコード値、制約値は定数にする）だけを適用した

## Tidy First（振る舞いを変えない整理）

1. `ScrumTeam`（productDiscovery.spi）に、副作用のない判定メソッド `isProductOwner(SnowflakeId)`・`isScrumMaster(SnowflakeId)`・`hasMember(SnowflakeId)` を追加した。`hasMember` はメンバーリストだけで判定する
2. `ScrumTeamRoleCheckImpl` の `Objects.equals(team.getPoEmployeeId(), …)` などの式を、1 のメソッドに置き換えた。判定の意味（PO・SM の比較、メンバーリストの包含）は変えていない
3. 同じクラスで 3 回繰り返していた `findById(id).map(…).orElse(false)` を private メソッド `teamMatches` にまとめた

整理 1〜3 の後、変更していない既存の `ScrumTeamRoleCheckImplTest`（15 件）・`ReviewScrumTeamQueryImplTest`（3 件）・`ScrumTeamTest` の既存分を実行し、すべて成功した。役割判定を使う既存の medium テスト（`StartSprintReviewMediumTest`・`PrepareSprintReviewMediumTest`・`ClassifyReviewFeedbackMediumTest`）も成功した。

## モジュールの配置

| 判断 | 内容 | 理由 |
|------|------|------|
| モジュール名 | `undecided.agiloom.releaseManagement` | agiloom 配下のモジュールは camelCase の英語名（`productDiscovery`・`outcomeAdaptation` など）。AD の BUC-AD-01〜03 はリリース計画・リリースノート・デプロイを扱い、後続の UC-AD-002〜008 も同じ境界に入るため、`releasePlanning`（BUC-AD-01 だけに合う名前）にはしない |
| モジュールの定義 | `@ApplicationModule(type = Type.OPEN)`・`@NullMarked`。spi（公開型）と internal（パッケージプライベート）に分ける | 既存の `outcomeAdaptation` と同じ |
| 他モジュールの参照 | 権限の判定は spi のポート `ReleasePlanningRoleCheck` で行い、実装 `ReleasePlanningRoleCheckImpl` は productDiscovery の internal に置く（依存の逆転） | spec「必要な参照は spi の照会ポート経由」。`ScrumTeamRoleCheck` と同じ形。releaseManagement は productDiscovery を参照しない |
| SR との関係 | outcomeAdaptation には同居させない | spec「AD 系は SR とは別のサブドメイン」 |

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| D1 | 状態の値集合 | PLANNED（計画中）・PREPARING（準備中）・PREPARED（準備完了）・IN_PROGRESS（実施中）・COMPLETED（完了）。登録時は PLANNED。物理モデルの RELEASED・CANCELLED は採らない | INF-AD-01 は物理モデルより優先される。英語名はステートマシン図に合わせた |
| D2 | release_code（物理モデルでは NOT NULL UNIQUE） | 列を作らない | INF-AD-01 にこの属性がなく、UC の入力にもない |
| D3 | 対象バージョン | `target_version VARCHAR(100) NOT NULL` | INF-AD-01 で必須。物理モデルに列も桁もないため、EVT の 100 文字を使う |
| D4 | リリース名の桁 | `name VARCHAR(100) NOT NULL` | 物理モデルの 100 が EVT の 255 より優先される |
| D5 | 依存関係 | `dependencies VARCHAR(1000)`。任意で、空白だけの入力は NULL にする | INF-AD-01 では任意の String。上位の資料に桁がないため EVT の 1000 を使う。空白の扱いは項目辞書 1.3（任意項目は NULL） |
| D6 | 計画日付 | `planned_date DATE NOT NULL` | INF-AD-01 と UC 制約1 で必須。物理モデルの「NULL 可」より優先される |
| D7 | 所属の単位 | `product_id BIGINT NOT NULL`。FK は張らない | 物理モデルにあり、INF-AD-01 とも矛盾しない。products は別モジュール（productDiscovery）の管理対象のため、モジュールをまたぐ FK は張らない（AGENTS.md） |
| D8 | 作成者 | `created_by BIGINT NOT NULL`（従業員の Snowflake ID） | INF-AD-01 で必須。既存の SR も操作者を ID で持つ |
| D9 | 一意性 | `UNIQUE (product_id, name, target_version)`。重複は 409 | INF-AD-01 の同一性（リリース名と対象バージョン）・単一性。判定をプロダクト単位にしたのは設計判断 |
| D10 | 実際のリリース日付・対象Epic・対象Story数 | 今回は列も入力も作らない | INF-AD-01 では任意で、UC-AD-001 の入力にもない |
| D11 | テーブル名 | `undecided_ag.releases` | 物理モデルの名前 |

物理モデルの `description`・`release_date`・`deleted_at` も、UC-AD-001 で使わないため今回は作らない。

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `POST /api/v1/products/{productId}/release-plans`、本文 `{"actorEmployeeId","name","targetVersion","plannedDate","dependencies"}`。201 と `ReleasePlanResponse`（ID は文字列） | ArchitectureTest の POST ルールは「201 Created を返す」。操作者を本文で受け取るのは既存の SR API と同じ |
| 照会 | 作成応答に計画を含め、`GET /api/v1/release-plans/{releasePlanId}`（200、なければ 404）も用意する。Command と Query のコントローラを分ける | spec 実装内容4。SR と同じ構成。ArchitectureTest の CQRS ルール |
| 権限 | 対象プロダクトのいずれかのチームの PO、または開発者（メンバーに含まれ PO でも SM でもない従業員）だけ。SM・チーム外の人・チームのないプロダクト・存在しない／論理削除済みのプロダクトは 403 | UC-AD-001 の関連アクターは ACT-02・ACT-04。SM（ACT-03）には広げない。開発者の定義は UC-SR-006 と同じ。存在しないプロダクトを 404 にしないのは、権限のない人にプロダクトの有無を明かさないため |
| 判定順 | Bean Validation（400）→ 権限（403）→ 重複（409）→ 保存 → イベント発行 | 権限のない人に重複の有無を明かさない |
| 最大文字数 | `ReleasePlan.NAME_MAX_LENGTH`・`TARGET_VERSION_MAX_LENGTH`・`DEPENDENCIES_MAX_LENGTH` を正とし、`@Size`・`@Column(length)`・ドメインの検査・テストが参照する | ADR-002 |
| 状態 | `ReleasePlanStatus` に英語コードを持ち、日本語ラベルは enum で対応付ける | ADR-003 |
| イベント | `ReleasePlanned(releasePlanId, productId, name, targetVersion, plannedDate, dependencies, createdBy, createdAt)` を保存の後に 1 回だけ発行する。拒否したときは発行しない | UC-AD-001 後置条件、spec 実装内容3。EVT-AD-001 の属性に、購読側が対象を特定できるよう productId を加えた |
| 同時の登録 | 事前確認をすり抜けた重複は DB の一意制約で拒否し、409 で返す。DB のメッセージは応答に含めない | 既存の SR と同じ |
| エラーメッセージ | 例外の英文メッセージと Bean Validation の既定メッセージを ProblemDetail の detail に入れる | agiloom の既存の例外ハンドラはどれも MessageSource（プロパティファイル）を使っておらず、この形が既存の流儀 |
| 日時 | 作成日時・更新日時は `Clock` から取る | spec 制約 |

## 実装内容

- releaseManagement（新規モジュール）
  - spi: `ReleasePlan`（JPA エンティティ）、`ReleasePlanStatus`、`ReleasePlanned`、`ReleasePlanningRoleCheck`
  - internal: `PlanReleaseCommand`、`PlanReleaseRequest`、`PlanReleaseCommandService`、`ReleasePlanRepository`、`ReleasePlanQueryService`、`ReleasePlanCommandController`、`ReleasePlanQueryController`、`ReleasePlanResponse`、`ReleasePlanExceptionHandler`、`ReleasePlanPermissionDeniedException`、`RequestIds`
- productDiscovery: `ReleasePlanningRoleCheckImpl`（新規）、`ScrumTeam`・`ScrumTeamRoleCheckImpl`（Tidy First）
- Flyway: `db/migration/ag/V20261213100000__add_releases_table.sql`

## 未対応・確認事項

- SCR-022 画面と登録完了メッセージの表示（基本フロー1・2・6）は実装していない（spec の実装内容は backend だけ）
- EVT-AD-001 の処理フロー2「関係者への通知」（イベントの購読）は実装していない
- 準備中以降の状態遷移（UC-AD-002 以降）は別の UC で扱う
- 項目辞書 1.3 の「任意項目は NULL 可・空文字不可」は【要確認】のままのため、確定したら依存関係の扱いを見直す

## テスト（アサーションは AssertJ、日時は Clock）

- small: `ReleasePlanStatusTest`、`ReleasePlanTest`（計画中での生成、必須、最大文字数の境界値、依存関係の正規化）、`PlanReleaseCommandServiceTest`（保存、保存後のイベント発行、権限、重複、判定順）、`ReleasePlanCommandControllerTest`（201・400・403・409）、`ReleasePlanQueryControllerTest`（200・404・400）、`ReleasePlanMigrationTest`（DDL の内容）、`ReleasePlanningRoleCheckImplTest`（PO・開発者の許可、SM・チーム外・削除済みの拒否、複数チーム）、`ScrumTeamTest`（Tidy First の判定メソッド）
- medium: `PlanReleaseMediumTest`（実際の Product・ScrumTeam、DB の列値と version、EVT-AD-001 の受信、照会、開発者は 201、SM・チーム外は 403、重複は 409、プロダクト単位の重複判定、最大文字数の保存、DB の一意制約）
