# Issue #790 UC-AD-017 レトロスペクティブを記録する 実装計画

## 対象

- UC-AD-017「レトロスペクティブを記録する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-08 レトロスペクティブの管理）
- 説明: スプリントの振り返り、改善アクションを記録する
- 関連アクター: ACT-03（スクラムマスター）、ACT-04（開発チーム）
- 前置条件: ユーザーがシステムにログインしていること。スプリントが既に存在すること
- 基本フロー: 1. レトロスペクティブ画面（SCR-026）にアクセスする → 2. 「レトロスペクティブを記録」を押す → 3. 振り返り内容、改善アクションを入力する → 4. 入力を保存する → 5. レトロスペクティブ（INF-AD-08）を登録する → 6. 登録完了メッセージを表示する
- 代替フロー 3a: 必須項目が未入力ならエラーメッセージを表示する
- 後置条件: レトロスペクティブ（INF-AD-08）を登録し、EVT-AD-011「レトロスペクティブが記録された」を発行する
- 制約1: 振り返り内容は必須。制約2: 振り返り内容は 2000 文字以内

## 前提

- 仕様: `spec790-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-017 レトロスペクティブを記録する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-08 レトロスペクティブの管理.md`（「レトロスペクティブ記録」の担当は ACT-03・ACT-04）
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-08 レトロスペクティブ_情報属性一覧.md`（必須は ID・対象Sprint・開催日時・作成者・作成日時。任意は Keep・Problem・Try・参加者数・更新日時。単一性は「1つのSprintに1つ」。状態は記録済→完了。INF-AD-09 改善アクションと 1 対多）
- EVT（正本ではない）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.イベント/EVT-AD-011 レトロスペクティブが記録された_イベント属性一覧.md`
- `2_RDRASpec/物理データモデル.md`・`2_RDRASpec/項目辞書.md`・`2_RDRASpec/論理データモデル.md` には AD 系の定義がないため、INF-AD-08 の情報属性一覧から列を決めた

## Tidy First（振る舞いを変えない整理）

1. T1: `internal/ReleasePlanPermissionDeniedException` の Javadoc の「リリース計画を操作する権限がない場合」を「リリース管理の操作に必要なプロダクトでの役割を持たない場合」に一般化した
2. T2: `internal/ReleasePlanExceptionHandler.handleEntityNotFound` の Javadoc の「操作・参照の対象（リリース計画と、計画に関連付く情報）」を「操作・参照の対象」に一般化した
3. T3: `releaseManagement/package-info.java` の説明を「他モジュールが管理する情報は直接参照せず、spi に置くポートで照会し、実装は情報を管理するモジュールの側に置く」に一般化した

3 回とも、新しいテスト 8 ファイル（`ReleasePlanningRoleCheckImplTest` は変更前の内容に戻した）を作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が成功（643 件、失敗 0）することを確かめてから戻した。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型がないことだけを理由に失敗する（Red）ことを確かめた。見つからないシンボルは `Retrospective`・`RetrospectiveStatus`・`RetrospectiveRecorded`・`RetrospectiveTargetSprint`・`RetrospectiveTargetSprintQuery`・`RetrospectiveTargetSprintQueryImpl`・`RecordRetrospectiveCommand`・`RecordRetrospectiveCommandService`・`RetrospectiveRepository`・`RetrospectiveQueryService`・`RetrospectiveCommandController` と、メソッド `isScrumMasterOrDeveloper` だけ
- 実装後の結果は「テスト結果」に書く

## RDRA 資料間の食い違いと解決

spec790-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性・制約の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | INF-AD-08 に「振り返り内容」という属性がない。UC は振り返り内容を必須・2000 文字以内とし、INF は Keep・Problem・Try をそれぞれ任意とする | 振り返り内容を Keep・Problem・Try の 3 項目とみなす。各項目は任意で 2000 文字以内。ただし、空白でない項目が 1 つもなければ 400 にする | フィールドの正本は INF、必須性の正本は UC 本文。この扱いなら両方を満たせる |
| R2 | 改善アクションを子エンティティにするか属性にするか | 属性（Try）にする。INF-AD-09 のテーブルは作らない | INF-AD-09 は別の情報で、記録するのは UC-AD-019（EVT-AD-012）。INF-AD-09 の必須項目（担当者・期限）は UC-AD-017 の入力にない |
| R3 | 初期状態 | 記録済（`RECORDED`）。区分値は `RECORDED`・`COMPLETED` の 2 値とし、DB の CHECK も 2 値にする | INF-AD-08 の状態遷移（記録済の遷移元は「-」）。spec の既定値とも一致する |
| R4 | イベント名 | `RetrospectiveRecorded`（EVT-AD-011） | UC と EVT 一覧の番号。クラス名は spec のとおり |
| R5 | 開催日時は INF では必須だが、UC の入力項目にない | 必須の入力にする | フィールドの正本は INF（#788 F2 と同じ考え方） |
| R6 | 作成者は INF では String | 操作者の従業員 ID（`created_by BIGINT`）として持つ | 権限の判定に操作者 ID が必要。`ReleaseNote` と同じ形 |
| R7 | UC 複合図ではモジュールが Outcome Adaptation Module | releaseManagement に置く | spec が releaseManagement を指定している |
| R8 | 画面 SCR-026 と基本フロー1・2・6 | API だけを作る | spec が frontend の変更を禁じている |
| R9 | 更新日時は INF では任意 | NOT NULL にし、登録時は作成日時と同じ値を入れる | #788 F10 と同じ |
| R10 | 対象Sprint は INF では String | `sprint_id BIGINT`（SnowflakeId）として持ち、FK は張らない | Sprint の ID は SnowflakeId。sprints は別モジュール（sprintExecution）のテーブルで、AGENTS.md はモジュールをまたぐ FK を禁じている |

## 設計判断

- API は `POST /api/v1/sprints/{sprintId}/retrospective`（1 つのスプリントに 1 件のため単数形。リリースノートの `/release-note` と同じ形）。本文は `{actorEmployeeId, heldAt, keep?, problem?, try?, participantCount?}`。201 で記録したレトロスペクティブを返し、ID は文字列にする
- Try は Java の予約語のため、Java では `tryItem` とし、Request と Response には `@JsonProperty("try")` を付けて JSON では `try` にする。DB の列は `keep_item`・`problem_item`・`try_item` とする
- スプリントは releaseManagement の spi に置くポート `RetrospectiveTargetSprintQuery`（`RetrospectiveTargetSprint(sprintId, productId)` を返す）で照会し、実装 `RetrospectiveTargetSprintQueryImpl` は sprintExecution の internal に置く（`outcomeAdaptation` の `ReviewTargetSprintQuery` と同じパターン）。論理削除済みのスプリントは存在しないものとして扱う。前置条件は存在だけを求めるため、スプリントの状態は問わない
- 役割はプロダクト単位で判定する。`ReleasePlanningRoleCheck.isScrumMasterOrDeveloper`（プロダクトのいずれかのチームの SM、またはメンバーで PO でも SM でもない従業員）を追加し、`ReleasePlanningPermissions.requireScrumMasterOrDeveloper` から呼ぶ。PO は含めない。既存の開発者の定義（`isTeamDeveloper`）は変えていない
- 判定順はスプリントの存在（404）→ 権限（403）→ 単一性（409）→ ドメインの入力規則（400）。Bean Validation の 400 はその前に返る。権限のない操作者に登録済みかどうかを明かさない
- 保存は `saveAndFlush`。同時の記録による一意制約（`uk_retrospectives_sprint`）違反はサービスで `IllegalStateException`（409）に変換し、DB のメッセージは応答に含めない。一意制約はマイグレーションとエンティティの `@Table(uniqueConstraints)` の両方に書く（テストのスキーマは Hibernate が生成するため）
- 保存の後に `RetrospectiveRecorded`（retrospectiveId・sprintId・heldAt・keep・problem・tryItem・createdBy・createdAt）を 1 回だけ発行する
- 参加者数の下限は 1（`Retrospective.PARTICIPANT_COUNT_MIN`）。資料に定めがないための設計判断で、Request の `@Min`・ドメイン・DB の CHECK はこの値に合わせる
- 例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に `RetrospectiveCommandController` を加えた
- コントローラーは POST だけを持つ（`ArchitectureTest` の CQRS 規則）。参照（UC-AD-018）は作らない

## 実装内容

- spi: `Retrospective`（`record`、桁数・下限の定数、`uk_retrospectives_sprint`）、`RetrospectiveStatus`、`RetrospectiveRecorded`、`RetrospectiveTargetSprint`、`RetrospectiveTargetSprintQuery` を追加。`ReleasePlanningRoleCheck` に `isScrumMasterOrDeveloper` を追加
- internal: `RecordRetrospectiveRequest`・`RecordRetrospectiveCommand`・`RecordRetrospectiveCommandService`・`RetrospectiveRepository`・`RetrospectiveQueryService`・`RetrospectiveResponse`・`RetrospectiveCommandController` を追加。`ReleasePlanningPermissions`（`requireScrumMasterOrDeveloper`）、`NotFoundExceptions`（`sprint`）、`ReleasePlanExceptionHandler`（`assignableTypes`、T2）、`ReleasePlanPermissionDeniedException`（T1、レトロスペクティブの記録の項目）を変更
- productDiscovery: `ReleasePlanningRoleCheckImpl` に `isScrumMasterOrDeveloper` を実装
- sprintExecution: `RetrospectiveTargetSprintQueryImpl` を追加
- Flyway: `backend/src/main/resources/db/migration/ag/V20261220100000__add_retrospectives_table.sql`（`undecided_ag.retrospectives`。FK なし、sprint_id の一意制約、status の CHECK 2 値、参加者数の CHECK）

## 影響範囲

- releaseManagement モジュール内の追加と変更、productDiscovery・sprintExecution の spi ポート実装の追加。既存のリリース管理 API と既存の役割判定 3 メソッドの振る舞いは変えていない
- releaseManagement は他事業領域の型・テーブルを参照しない。frontend・api-gateway は変えていない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `RetrospectiveStatusTest` | small | 状態のコード値 2 つと日本語ラベル |
| `RetrospectiveTest` | small | `record` の値・初期状態 RECORDED・作成日時と更新日時、Keep・Problem・Try のどれか 1 つで記録できること、すべて未入力・空白で拒否、空白を null にすること、null 引数、文字数の境界（各 2000）、参加者数の下限 |
| `RecordRetrospectiveCommandServiceTest` | small | 保存する値、権限をスプリントのプロダクトで SM または開発者として判定すること、保存の後に 1 回だけ発行すること、イベントの属性、404・403・409 の判定順、一意制約違反の 409 への変換、拒否したときに保存も発行もしないこと |
| `RetrospectiveCommandControllerTest` | small | 201 の応答（`try`）、コマンドへの受け渡し、400（最大長・下限・開催日時・ID・壊れた JSON）、404・403・409、problem+json |
| `RetrospectiveMigrationTest` | small | ファイル名とバージョン、一意制約、FK がないこと、列定義と定数の一致、status の CHECK 2 値、参加者数の CHECK、改善アクションのテーブルがないこと |
| `RetrospectiveTargetSprintQueryImplTest` | small | 未削除のスプリントは状態によらず ID とプロダクト ID を返すこと、論理削除済み・存在しないスプリントは空 |
| `ReleasePlanningRoleCheckImplTest`（追加） | small | `isScrumMasterOrDeveloper` の SM・開発者・PO・チーム外・複数チーム・チームなし・削除済み・存在しないプロダクト |
| `RecordRetrospectiveMediumTest` | medium | 実 DB の行、イベントの受信、SM・開発者は 201、PO・チーム外・チームなしは 403、存在しない・削除済みスプリントは 404、3 項目すべて空白・省略で 400、2000 文字の境界、2 回目の記録の 409、一意制約 |

## テスト結果

- small: `./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*' --tests 'undecided.agiloom.productDiscovery.internal.ReleasePlanningRoleCheckImplTest' --tests 'undecided.agiloom.sprintExecution.internal.RetrospectiveTargetSprintQueryImplTest'` が成功（releaseManagement 701 件＝既存 643 件＋新規 58 件、`ReleasePlanningRoleCheckImplTest` 40 件＝既存 29 件＋追加 11 件、`RetrospectiveTargetSprintQueryImplTest` 6 件。失敗 0）
- small 全体: `./gradlew :backend:test` が成功（5594 件、失敗 0、スキップ 1。スキップは既存の `ModulithTest` の `@Disabled`）
- 構造: `ArchitectureTest`（12 件）・`ModulithTest`（5 件、スキップ 1 件は既存の `@Disabled`）が成功
- medium: `./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.internal.RecordRetrospectiveMediumTest'` が成功（16 件、失敗 0）

## 未対応・確認事項

- 画面 SCR-026 と、基本フロー1・2・6 の画面操作は作らない（R8）
- 改善アクション（INF-AD-09）の記録とテーブル、参照（UC-AD-018）、完了への遷移は作らない（記録の UC の範囲外）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
