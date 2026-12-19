# Issue #1034 UC-QL-002 Definition of Doneを更新する 実装計画

## 対象

- UC-QL-002「Definition of Doneを更新する」（RDRA: AG-05 品質検証、BUC-QL-01 完成の定義の管理）
- 関連アクター: ACT-03（スクラムマスター）、ACT-04（開発者）
- 前置条件: ログインしていること、Definition of Done（INF-QL-01）が既に存在すること
- 基本フロー: 4. 完成基準の項目を修正する → 5. 保存する → 6. INF-QL-01 を更新する → 7. 完了メッセージ
- 代替フロー 4a: 必須項目が未入力の場合はエラーにする
- 後置条件: INF-QL-01 が更新され、EVT-QL-002「Definition of Doneが更新された」が発行される（基本フロー6の完了後）
- 制約1: 完成基準の項目は必須入力。制約2: 各項目は500文字以内

## 前提

- 仕様: `spec1034-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-05 品質検証/03.システム境界/01.ユースケース/UC-QL-002 Definition of Doneを更新する.md`
- 参照: EVT-QL-002・Definition_of_Done 属性一覧・SCR-019（いずれも正本ではない）、情報一覧（INF-QL-01 は履歴管理要 Y・証跡要 Y）、BUC-QL-01
- #1033（UC-QL-001、`docs/plans/issue-1033-plan.md`）で作った qualityVerification モジュールに更新を足す。更新の形は #1017（UC-PR-002、`docs/plans/issue-1017-plan.md`）を雛形にした

## RDRA の矛盾・欠落の解決

| # | 矛盾・欠落 | 解決 | 根拠 |
|---|-----------|------|------|
| M1 | SCR-019 は DoD を最大2000文字、UC 制約2 は各項目500文字 | UC を採用し、各項目 `DefinitionOfDone.CRITERION_MAX_LENGTH`（500）文字以内 | UC が制約の正本。画面仕様は正本ではない（#1033 M3 と同じ） |
| M2 | EVT-QL-002 の「完成基準」は 1 つのテキスト | 項目の内容のリスト（入力の順）にする | DoD は項目のリストを持つ（#1033 M2）。EVT 属性一覧は正本ではない |
| M3 | 属性一覧の team_id は UUID | スクラムチームの Snowflake ID（`scrum_team_id`） | #1033 M5 |
| M4 | spec「終端ステータスの更新は 409」 | 適用しない | DoD は状態を持たない（#1033 M8） |
| M5 | UC の修正対象は「完成基準の項目」で、タイトルに触れていない | タイトルは更新しない。本文に含めても無視する | UC 基本フロー4。#1017 D8（UC の修正対象外の項目は無視する）と同じ |
| M6 | 情報一覧で証跡要 Y、属性一覧に更新者がない | 更新者は EVT-QL-002 の `updatedBy` としてイベント発行ログに残す。列は追加しない | #1017 と同じ。列の追加は要求ソースにない |
| M7 | spec「マイグレーションが必要なら V20261230100000 以降」 | 追加しない | 必要な列は `V20261228100000__add_definitions_of_done_tables.sql` にすべてある（title・version・updated_at、項目の content・display_order） |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | `PUT /api/v1/scrum-teams/{scrumTeamId}/definition-of-done` で 200 を返す。応答は定義と同じ `DefinitionOfDoneResponse` | DoD はチームごとに 1 つ（#1033 D1）。#1017 も定義と同じパスに PUT している |
| D2 | 判定順は 権限（403）→ DoD があること（404）→ ドメインの入力規則（400）。リクエスト単位の Bean Validation（400）はコントローラーで先に行う | 権限のない操作者に DoD の有無を明かさない（#1033 D5、#1017 D4） |
| D3 | 完成基準の項目は全件入れ替える。新しい項目に Snowflake ID を採番し、旧項目は orphanRemoval で削除する。集約の同じリストを `clear()` してから加える | 項目に一意制約がないため、#1017 D1 の「INSERT が DELETE より先に実行されて一意制約に違反する」問題は起きない。同じ内容の項目を許す（#1033 D3）ため、内容での突き合わせは一意に決まらない |
| D4 | タイトル・定義者・定義日時・チームは変えない | M5。列は `updatable = false`（タイトルを除く） |
| D5 | 同時の更新は version の楽観ロックで検出し、`OptimisticLockingFailureException` のまま伝えて 409（`w.ag.ql.2005`）にする。本文に version を持たない。ORM のメッセージは応答とログに含めない | AGENTS.md「排他制御は version 列による楽観ロック」。#1017 D5 と同じ |
| D6 | DoD がないチームの更新は専用の `DefinitionOfDoneNotFoundException` で 404（`w.ag.ql.2004`）にする | 本モジュールは業務エラーを専用の型で表す（`DefinitionOfDoneAlreadyDefinedException`） |
| D7 | マイグレーションは追加しない | M7 |
| D8 | 項目が更新前と同じでも保存し、イベントを発行する | 更新操作の履歴を残す（#1017 D7 と同じ） |
| D9 | EVT-QL-002 は `DefinitionOfDoneUpdated(definitionOfDoneId, scrumTeamId, criteria, updatedBy, updatedAt)`。値は保存した集約と操作者から作る | EVT-QL-002 の属性（ID・発生日時・完成基準・チーム）と証跡要 Y（M6） |
| D10 | `DefinitionOfDoneChangeHistoryListener`（`@ApplicationModuleListener`、受信時に INFO `i.ag.ql.1001`）を置き、更新ごとに EVT-QL-002 をイベント発行ログ（event_publication）へ保存する。履歴のテーブルは作らない | 情報一覧で INF-QL-01 は履歴管理要 Y。AGENTS.md「状態遷移の履歴はロングタームイベントで担保し、専用の監査ログは持たない」。Spring Modulith はトランザクションに結び付いたリスナーがあるイベントだけを発行ログに保存する（#1017 D6） |
| D11 | 存在しないチーム、論理削除済みプロダクトのチームは 403 | #1033 D7 と同じ（ポートは存在とメンバーかどうかを区別しない） |

## 権限

定義（#1033）と同じ。対象チームの SM と開発者は更新でき、PO・他チームの従業員・存在しないチーム・論理削除済みプロダクトのチームは 403。判定は `QualityVerificationRoleCheck.isScrumMasterOrDeveloperOfTeam` を `QualityVerificationPermissions.requireScrumMasterOrDeveloper` から使う。

## API

- `PUT /api/v1/scrum-teams/{scrumTeamId}/definition-of-done`
- 本文: `{"actorEmployeeId": "…", "criteria": ["…", …]}`（title は持たない。含めても無視する）
- 200: `{id, scrumTeamId, title, criteria: […], createdBy, createdAt, updatedAt}`（ID は文字列、criteria は入力の順）
- 400: criteria の欠落・空・null 要素・空白・最大文字数の超過、数値でない ID（パス・操作者）、読めない本文
- 403: 操作者がチームの SM でも開発者でもない（D11 を含む）
- 404: チームに DoD が定義されていない
- 409: 同時の更新と競合した
- エラー応答は RFC 9457（application/problem+json）で `messageId` を含み、スタックトレースを含めない

## 永続化

- マイグレーションは追加しない（D7）
- `definitions_of_done` の同じ行の `updated_at`（Clock の時刻を ChronoUnit.MICROS に切り捨て、#1287）と `version` を更新し、`definition_of_done_criteria` の旧項目の行を削除して新しい項目の行を入れる

## Tidy First（振る舞いを変えない整理）

1. T1: `DefinitionOfDone` のコンストラクタにある項目の配置ループを、private の `placeCriteria` に抽出した（同じリストに加える形を保つ）
2. T2: `DefineDefinitionOfDoneCommandService.toCriteria` を、パッケージプライベートの `DefinitionOfDoneCriterionInputs.toCriteria` に移した
3. T3: 権限の判定を、パッケージプライベートの `QualityVerificationPermissions.requireScrumMasterOrDeveloper` に抽出した（定義のときの例外メッセージは同じ）。`QualityVerificationRoleCheck` と `QualityVerificationPermissionDeniedException` の Javadoc に、更新（UC-QL-002）も対象だと書き加えた

整理の間は新しいテストを作業ツリーの外へ退避し、各回の後に `./gradlew :backend:test --tests 'undecided.agiloom.qualityVerification.*' --tests 'undecided.ModulithTest' --tests 'undecided.ArchitectureTest*'` が通ること（64 件、失敗 0、スキップ 1）を確かめてから、新しいテストを戻した。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の型・メソッド（`DefinitionOfDone.updateCriteria`、`DefinitionOfDoneUpdated`、`UpdateDefinitionOfDoneCommand`、`UpdateDefinitionOfDoneCommandService`、`DefinitionOfDoneRepository.findByScrumTeamId`、`DefinitionOfDoneNotFoundException`、`DefinitionOfDoneChangeHistoryListener`）の不足だけで失敗すること（Red、エラー 49 件）を確かめてから実装した
- small: `DefinitionOfDoneTest`（UpdateCriteria）、`UpdateDefinitionOfDoneCommandServiceTest`、`UpdateDefinitionOfDoneControllerTest`、`QualityVerificationExceptionHandlerLoggingTest`（404・409 の分岐を追加）、`DefinitionOfDoneChangeHistoryListenerTest`
- medium（Testcontainers）: `UpdateDefinitionOfDoneMediumTest`
- 誤実装を入れて、識別テストが意図した理由で失敗することを確かめた（確かめた後に元へ戻した）
  - 項目のリストを `clear()` しない（旧項目が残る）: small の 8 件が失敗した
- アサーションは AssertJ のみ

## 未解決の事項

- テストのスキーマ（Hibernate の create-drop）では、Spring Modulith の `event_publication.serialized_event` が `varchar(255)` になる（`JpaEventPublication.serializedEvent` は長さを指定していない）。EVT-QL-002 の本文が 255 文字を超える更新（例: 500 文字の項目）は、発行ログの INSERT が失敗して保存できない。medium の「項目が最大文字数ちょうど」のテストがこの理由で失敗する。列を `text` にすると通ることを確かめた。本番のスキーマで `event_publication` を作るマイグレーションはリポジトリにない。#1017 の EVT-PR-002（変更理由は最大 1000 文字）も同じ制約を受ける。モジュールをまたぐ基盤の扱いのため、今回の変更では決めない

## スコープ外

- SCR-019 の画面・編集ボタン・更新完了メッセージ（基本フロー 1〜3・7。バックエンドのみ）
- タイトルの更新（M5）
- EVT-QL-002 を受信する他モジュール（購読する UC が定義されていない。D10 のリスナーはモジュール内で履歴を残すためのもの）
- DoD の参照（UC-QL-003）、変更履歴の参照
- 既存の問題（観測事実として記録し、今回は修正しない）: 情報一覧.md に merge conflict マーカーが残っている
