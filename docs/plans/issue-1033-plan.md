# Issue #1033 UC-QL-001 Definition of Doneを定義する 実装計画

## 対象

- UC-QL-001「Definition of Doneを定義する」（RDRA: AG-05 品質検証、BUC-QL-01 完成の定義の管理）
- 関連アクター: ACT-03（スクラムマスター）、ACT-04（開発者）
- 前置条件: ログインしていること
- 基本フロー: 3. 完成基準の項目（コードレビュー、テスト、ドキュメントなど）を入力する → 5. Definition of Done（INF-QL-01）を登録する
- 代替フロー 3a: 必須項目が未入力の場合はエラーにする
- 後置条件: INF-QL-01 が登録され、EVT-QL-001「Definition of Doneが定義された」が発行される（基本フロー5の完了後）
- 制約1: 完成基準の項目は必須入力。制約2: 各項目は500文字以内

## 前提

- 仕様: `spec1033-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-05 品質検証/03.システム境界/01.ユースケース/UC-QL-001 Definition of Doneを定義する.md`
- 参照: Definition_of_Done属性一覧、情報一覧、ステートマシン図・ステート一覧、EVT-QL-001（正本ではない）、SCR-019 Release Readiness（正本ではない）、BUC-QL-01、UC-QL-002、DDD モデル候補
- 既存の qualityVerification は `package-info.java`（`@ApplicationModule(type = Type.OPEN)`）だけのため、priorityDecision の UC-PR-001（`docs/plans/issue-1016-plan.md`）を雛形にした

## RDRA の矛盾・欠落の解決

spec の優先順位（項目辞書 → 物理データモデル → UC 本文。EVT 属性一覧・画面仕様は正本ではない）で解決した。

| # | 矛盾・欠落 | 解決 | 根拠 |
|---|-----------|------|------|
| M1 | 項目辞書・物理データモデルに DoD の定義がない | 列と桁数を下の「永続化」で決める | spec「定義がない場合は列と桁数を計画ドキュメントで決めて記録する」 |
| M2 | 属性一覧の criteria は 1 つの Text、UC は「各項目は500文字以内」 | DoD 集約に完成基準の項目を複数持たせ、子テーブルに入力の順で保存する。各項目 1〜500 文字、1 件以上必須 | UC が必須性の正本。単一の Text では「各項目」の制約を検証できない。DDD モデル候補でも基準項目は値の単位 |
| M3 | SCR-019 は DoD を最大2000文字とする | 採用しない | 画面仕様は正本ではない。UC 制約2 を優先する |
| M4 | SCR-019 の編集権限（PO・品質担当・リリース責任者）が UC のアクター（SM・開発者）と異なる | 対象チームの SM と開発者だけに許す。PO は含めない | UC が正本。既存の流儀もアクターから権限を決める（`PriorityDecisionRoleCheck`） |
| M5 | 属性一覧の team_id が UUID | スクラムチームの Snowflake ID（BIGINT、`scrum_team_id`）にする | AGENTS.md の ID 規約。チームの正本 `ScrumTeam` の ID は SnowflakeId |
| M6 | 属性一覧の version が Integer | 楽観ロック用の `@Version`、BIGINT、DEFAULT 0 | AGENTS.md「排他制御は version 列による楽観ロック」。既存の評価基準と同じ |
| M7 | title は属性一覧で必須、UC に記載なし | 必須、最大100文字 | 属性一覧（INF-QL-01）。桁数は既存の名称（ScrumTeam.name、評価項目名）に合わせた |
| M8 | DoD の状態モデルがない | 状態列を持たない。未定義は DoD がないことで表す | ステート一覧に DoD がない |
| M9 | 情報一覧で証跡要が Y、属性一覧に作成者がない | `created_by`（定義者の従業員 ID）を持つ | 情報一覧の証跡要 Y |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | DoD はスクラムチームごとに 1 つ（`scrum_team_id` に一意制約 `uk_definitions_of_done_scrum_team`）。定義済みのチームへの定義は 409 | BUC-QL-01 は新規定義と更新で分岐し、UC-QL-002 の前置条件は「DoD が既に存在すること」。定義は未定義のチームに対して行う。spec「業務競合は409」 |
| D2 | 定数（ADR-002）: `DefinitionOfDone.TITLE_MAX_LENGTH = 100`、`CRITERION_MAX_LENGTH = 500`。検証・`@Column(length)`・`@Size`・テストはこの定数を参照する | M1・M7、UC 制約2 |
| D3 | title・項目は空白だけなら未入力（400）。前後の空白は保持する。項目の重複は禁止しない。項目数の上限は設けない | 要求ソースに一意性・上限の規定がないため、要件を足さない |
| D4 | 開発者は `ProductTeamRoles.isDeveloper`（メンバーに含まれ PO でも SM でもない従業員）、チームの判定は `ProductTeamRoles.teamMatches` を使う | 既存の定義にそろえる |
| D5 | 判定の順は 権限（403）→ 定義済み（409）→ ドメインの入力規則（400）。リクエスト単位の Bean Validation（400）はコントローラーで先に行う | 権限のない操作者に定義済みかどうかを明かさない（issue-1016-plan D8 と同じ） |
| D6 | 同時の定義による一意制約違反は `saveAndFlush` で検出し 409 に変換する。DB のメッセージは返さない | 前置条件の違反と同じ扱い |
| D7 | 存在しないチーム、論理削除済みプロダクトのチームは 403（404 にしない） | 作成操作で、このモジュールに存在しない対象エンティティはない。チームは他モジュールの情報で、ポートは存在とメンバーかどうかを区別しない。非メンバーにチームの存在を明かさない（issue-1016 D7 と同じ） |
| D8 | 操作者は本文の `actorEmployeeId`（文字列の ID）で受け取る | 既存 API と同じ。認証は API Gateway の責務 |
| D9 | EVT-QL-001 は `DefinitionOfDoneDefined(definitionOfDoneId, scrumTeamId, criteria, definedBy, definedAt)`。値は保存した集約から作る | EVT-QL-001 の属性（ID・チーム・完成基準・発生日時）に対応。definedBy は証跡要 Y（M9）。受信側は作らない |
| D10 | 業務エラー（400・403・409）は `QualityVerificationExceptionHandler` が `LogIdBasedLogger.warn(id, detail)` でメッセージID付きの WARN を 1 回だけ記録する。ID は `w.ag.ql.2001`（入力不正）・`w.ag.ql.2002`（権限なし）・`w.ag.ql.2003`（定義済み）で、`i18n/log-messages.properties` の文言の先頭に ID を書く。エラー応答（ProblemDetail）にも `messageId` プロパティでメッセージID を含める | spec「エラー応答・画面にはメッセージID（例外コード）を含める」。既存の priorityDecision はログにだけ ID を出すため、応答への追加はこのモジュールで行う |
| D11 | Flyway の medium テストは、DoD のテーブルを作るスクリプトだけを一時ディレクトリにコピーし、Testcontainers の PostgreSQL に作った新しい database へ Flyway API で適用する | テストプロファイルは Hibernate の create-drop でスキーマを作り、アプリ起動時に Flyway を適用しない。ag フォルダには同じバージョンのスクリプト（`V20261115130000__add_sprint_settings_table.sql` と `V20261115130000__add_sprints_table.sql`）があり、他スキーマ（undecided_items・undecided_nt）も参照するため、フォルダ全体は適用できない（今回の対象外） |

## 権限

| 操作者 | 結果 |
|--------|------|
| 対象チームの SM（メンバーリストに含まれていなくてもよい） | 定義できる |
| 対象チームの開発者（メンバーに含まれ PO でも SM でもない） | 定義できる |
| 対象チームの PO（メンバーに含まれていても） | 403 |
| 他チームのメンバー・無関係な従業員 | 403 |
| 存在しないチーム、論理削除済みプロダクトのチーム | 403（D7） |

判定は qualityVerification の spi に置くポート `QualityVerificationRoleCheck.isScrumMasterOrDeveloperOfTeam` で行い、実装 `QualityVerificationRoleCheckImpl` は productDiscovery の internal に置く（spec「呼び出し側 spi にポートを定義し所有モジュール側が実装する」）。

## API

- `POST /api/v1/scrum-teams/{scrumTeamId}/definition-of-done`
- 本文: `{"actorEmployeeId": "…", "title": "…", "criteria": ["コードレビュー済み", "テスト合格", …]}`
- 201: `{id, scrumTeamId, title, criteria: […], createdBy, createdAt, updatedAt}`（ID は文字列、criteria は入力の順）
- 400: title・criteria の欠落・空・空白、criteria の null 要素、最大文字数の超過、数値でない ID（パス・操作者）、読めない本文
- 403: 操作者がチームの SM でも開発者でもない（D7 を含む）
- 409: チームに DoD が定義済み（同時の定義を含む）
- エラー応答は RFC 9457（application/problem+json）で `messageId` を含み、スタックトレースを含めない

## 永続化

`backend/src/main/resources/db/migration/ag/V20261228100000__add_definitions_of_done_tables.sql`（ag フォルダの既存の最大 V20261227100000 より後。V20261228 はどのフォルダでも未使用）

- `undecided_ag.definitions_of_done`: id BIGINT PK、scrum_team_id BIGINT NOT NULL（FK なし、UNIQUE）、title VARCHAR(100) NOT NULL、created_by BIGINT NOT NULL、version BIGINT NOT NULL DEFAULT 0、created_at TIMESTAMP NOT NULL、updated_at TIMESTAMP NOT NULL
- `undecided_ag.definition_of_done_criteria`: id BIGINT PK、definition_of_done_id BIGINT NOT NULL（同じスキーマの definitions_of_done への FK）、content VARCHAR(500) NOT NULL、display_order INTEGER NOT NULL
- 作成日時・更新日時は `LocalDateTime.now(clock)` を集約で ChronoUnit.MICROS に切り捨てる（#1287）

## Tidy First（振る舞いを変えない整理）

1. T1: `qualityVerification/package-info.java` に、モジュールの役割（AG-05 品質検証）と、他モジュールの情報を spi のポートで照会する方針の Javadoc を書いた

T2・T3 は行っていない。qualityVerification には `package-info.java` 以外のコードがなく、役割の判定に使う `ProductTeamRoles`（`teamMatches`・`isDeveloper`）は既に共通化されているため、振る舞いを変えずに整理する対象が見つからなかった（spec は「対象がある場合」）。

整理の間は新しいテストを作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.ModulithTest' --tests 'undecided.ArchitectureTest*'` が通ること（ModulithTest 5 件・スキップ 1、ArchitectureTest 12 件、失敗 0）を確かめてから、新しいテストを戻した。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の 11 の型（DefinitionOfDone、DefinitionOfDoneCriterion、DefinitionOfDoneDefined、QualityVerificationRoleCheck、DefineDefinitionOfDoneCommand、DefineDefinitionOfDoneCommandService、DefinitionOfDoneRepository、DefinitionOfDoneCommandController、QualityVerificationExceptionHandler、QualityVerificationPermissionDeniedException、QualityVerificationRoleCheckImpl）の不足だけで失敗すること（エラー 87 件、すべて「シンボルを見つけられません」）を Red として確かめてから実装した
- small: `DefinitionOfDoneTest`、`DefineDefinitionOfDoneCommandServiceTest`、`DefinitionOfDoneCommandControllerTest`、`QualityVerificationExceptionHandlerLoggingTest`、`QualityVerificationRoleCheckImplTest`
- medium（Testcontainers）: `DefineDefinitionOfDoneMediumTest`（API から DB・イベントまで）、`DefinitionOfDoneMigrationMediumTest`（実 PostgreSQL への Flyway 適用、D11）
- アサーションは AssertJ のみ

## スコープ外

- SCR-019 の画面と登録完了メッセージ（spec の実装方針は qualityVerification モジュールのバックエンド）
- DoD の更新（UC-QL-002）・参照（UC-QL-003）
- EVT-QL-001 を受信する側（購読する UC が定義されていない）
- sprintExecution のインクリメント確認の `definitionOfDoneSatisfied` と DoD の連携（要求にない）
- 既存の問題（観測事実として記録し、今回は修正しない）: 情報一覧.md に merge conflict マーカーが残っている。ag フォルダ内・フォルダ間でマイグレーションのバージョンが重複している
