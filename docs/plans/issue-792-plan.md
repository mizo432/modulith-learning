# Issue #792 UC-AD-019 改善アクションを記録する 実装計画

## 対象

- UC-AD-019「改善アクションを記録する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-08 レトロスペクティブの管理）
- 説明: 改善アクション、担当者、期限を記録する
- 関連アクター: ACT-03（スクラムマスター）、ACT-04（開発チーム）
- 入力: 改善アクション、担当者、期限
- 代替フロー 3a: 必須項目が未入力ならエラーメッセージを表示する
- 後置条件: 改善アクション（INF-AD-09）を登録し、EVT-AD-012「改善アクションが記録された」を発行する
- 制約1: 改善アクションと担当者は必須。制約2: 改善アクションは 1000 文字以内

## 前提

- 仕様: `spec792-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-019 改善アクションを記録する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-08 レトロスペクティブの管理.md`（制約1: 改善アクション・担当者・期限は必須。制約2: 改善アクションの記録・更新は SM と開発者だけ）
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-09 改善アクション_情報属性一覧.md`（必須は ID・アクション名・内容・担当者・期限・状態・作成者・作成日時。任意は優先度・効果・関連レトロスペクティブ・更新日時。同一性は「アクション名・担当者・期限が同じなら同じ改善アクション」。状態は未着手→実行中→完了→効果確認中。INF-AD-08 と多対1）
- EVT（正本ではない）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.イベント/EVT-AD-012 改善アクションが記録された_イベント属性一覧.md`（アクション名 255 文字・内容 2000 文字・担当者 255 文字）
- `2_RDRASpec/物理データモデル.md`・`2_RDRASpec/項目辞書.md`・`2_RDRASpec/論理データモデル.md` には改善アクションの定義がないため、INF-AD-09 の情報属性一覧から列を決めた
- #790 で実装した `Retrospective`（INF-AD-08）と、spi のポート `RetrospectiveTargetSprintQuery`・`ReleasePlanningRoleCheck.isScrumMasterOrDeveloper` を再利用する

## Tidy First（振る舞いを変えない整理）

1. T1: `spi/ReleasePlanningRoleCheck.isScrumMasterOrDeveloper` の Javadoc を、レトロスペクティブの記録だけでなく BUC-AD-08 の記録（レトロスペクティブ UC-AD-017・改善アクション UC-AD-019）を対象とする書き方に一般化した
2. T2: `internal/ReleasePlanningPermissions.requireScrumMasterOrDeveloper` の Javadoc を同じように一般化した
3. T3: `spi/RetrospectiveTargetSprintQuery` と `spi/RetrospectiveTargetSprint` の Javadoc を、改善アクションの記録でスプリントの存在と権限判定のプロダクトを得るのにも使うことが分かる書き方に一般化した

3 回とも、新しいテスト 6 ファイルを作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が成功（714 件、失敗 0）することを確かめてから戻した。T1〜T3 は Javadoc だけの変更でバイトコードが変わらないため、T2・T3 の後の実行では Gradle の test タスクが UP-TO-DATE になった。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型がないことだけを理由に失敗する（Red）ことを確かめた。見つからないシンボルは `ImprovementAction`・`ImprovementActionStatus`・`ImprovementActionRecorded`・`RecordImprovementActionCommand`・`RecordImprovementActionCommandService`・`ImprovementActionRepository`・`ImprovementActionQueryService`・`ImprovementActionCommandController` だけ
- 実装後の結果は「テスト結果」に書く

## RDRA 資料間の食い違いと解決

spec792-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性・制約の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | UC の「改善アクション」（必須・1000 文字以内）に当たる INF の属性が明示されていない | UC の「改善アクション」は内容（content）とし、必須・1000 文字以内（`CONTENT_MAX_LENGTH = 1000`）。EVT の 2000 は採らない | 必須性・制約の正本は UC 本文で、EVT は正本ではない |
| R2 | アクション名は INF で必須だが、UC の入力になく桁数の定めもない | 必須・255 文字以内 | フィールドの正本は INF（#783 R3、#788 F2 と同じ）。桁数は EVT-AD-012 に合わせた |
| R3 | 関連レトロスペクティブは INF #9 では任意。INF の関連情報と ER 図では INF-AD-08 と多対1 | 必須。パス `/api/v1/retrospectives/{retrospectiveId}/improvement-actions` で指定し、`retrospective_id BIGINT NOT NULL` に同じスキーマの `retrospectives(id)` への FK を張る | BUC-AD-08 制約2 の権限判定に必要なプロダクトは、レトロスペクティブ → スプリント → プロダクトの順でしか得られない（#783 R12 と同じ）。同じモジュール・同じスキーマ内の FK は `release_feedbacks` に先例がある |
| R4 | 期限は UC 制約1 の必須項目に挙がっていないが、BUC 制約1 と INF は必須 | 必須（`due_date DATE NOT NULL`） | UC は任意とは書いていない（#783 R2 と同じ） |
| R5 | 担当者は INF では名前の文字列 | 名前の文字列で必須・255 文字以内 | 項目の正本は INF-AD-09。桁数は EVT-AD-012 に合わせた |
| R6 | 作成者は INF では String | 操作者の従業員 ID（`created_by BIGINT`）として持つ | #790 R6 と同じ。権限の判定に操作者 ID が必要 |
| R7 | 同一性の範囲 | レトロスペクティブごとに一意（`uk_improvement_actions_identity UNIQUE (retrospective_id, name, assignee, due_date)`）。重複は 409 | 全体で一意にすると、別のスプリントで同じ改善アクションを記録できなくなる（#783 R6 と同じ考え方） |
| R8 | 状態のコード値 | `NOT_STARTED`（未着手）・`IN_PROGRESS`（実行中）・`COMPLETED`（完了）・`EFFECT_VERIFYING`（効果確認中）の 4 値。DB の CHECK も 4 値で、初期状態は `NOT_STARTED` | INF-AD-09 の状態遷移と ADR-003 |
| R9 | 優先度・効果（INF では任意） | 作らない | UC の入力にない（#783 R8、#788 F7 と同じ） |
| R10 | 更新日時（INF では任意） | NOT NULL にし、登録時は作成日時と同じ値を入れる | #790 R9、#788 F10 と同じ |
| R11 | Retrospective の子エンティティか独立した集約か | 独立した集約にし、レトロスペクティブを ID で参照する | INF-AD-09 は独自の ID・状態遷移・更新 UC（UC-AD-020）を持つ。既存の `Retrospective` を変えずに済む |
| R12 | 画面 SCR-026 と基本フロー1・2・6 | API だけを作る | spec が frontend の変更を禁じている |

## 設計判断

- API は `POST /api/v1/retrospectives/{retrospectiveId}/improvement-actions`（1 つのレトロスペクティブに複数付くため複数形）。本文は `{actorEmployeeId, name, content, assignee, dueDate}`。201 で記録した改善アクションを返し、ID は文字列、期限は `yyyy-MM-dd` にする
- 判定順はレトロスペクティブの存在（404）→ スプリントの存在（404、論理削除済みを含む）→ 権限（403）→ 同一性（409）→ ドメインの入力規則（400）。Bean Validation の 400 はその前に返る。権限のない操作者に同じ改善アクションの有無を明かさない
- 権限は既存の `ReleasePlanningPermissions.requireScrumMasterOrDeveloper` で判定する。`ReleasePlanningRoleCheck` にメソッドは足さない
- 保存は `saveAndFlush`。同時の記録による一意制約違反はサービスで `IllegalStateException`（409）に変換し、DB のメッセージは応答に含めない。一意制約はマイグレーションとエンティティの `@Table(uniqueConstraints)` の両方に書く（テストのスキーマは Hibernate が生成するため）
- 保存の後に `ImprovementActionRecorded`（improvementActionId・retrospectiveId・name・content・assignee・dueDate・createdBy・createdAt）を 1 回だけ発行する。EVT-AD-012 の属性に関連レトロスペクティブの ID を加えた
- 期限が過去かどうかと、レトロスペクティブの状態（完了かどうか）は判定しない。資料に定めがないため
- 例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に `ImprovementActionCommandController` を加えた
- コントローラーは POST だけを持つ（`ArchitectureTest` の CQRS 規則）。参照（UC-AD-021）と更新（UC-AD-020）は作らない。クエリサービスは記録の応答で読み直すための `findById` だけを持つ

## 実装内容

- spi: `ImprovementAction`（`record`、桁数の定数、`uk_improvement_actions_identity`）、`ImprovementActionStatus`、`ImprovementActionRecorded` を追加。`ReleasePlanningRoleCheck`・`RetrospectiveTargetSprintQuery`・`RetrospectiveTargetSprint` は Javadoc だけ変更（T1・T3）
- internal: `RecordImprovementActionRequest`・`RecordImprovementActionCommand`・`RecordImprovementActionCommandService`・`ImprovementActionRepository`・`ImprovementActionQueryService`・`ImprovementActionResponse`・`ImprovementActionCommandController` を追加。`NotFoundExceptions`（`retrospective`）、`ReleasePlanExceptionHandler`（`assignableTypes`）、`ReleasePlanPermissionDeniedException`（Javadoc に改善アクションの記録の項目）、`ReleasePlanningPermissions`（Javadoc、T2）を変更
- Flyway: `backend/src/main/resources/db/migration/ag/V20261221100000__add_improvement_actions_table.sql`（`undecided_ag.improvement_actions`。`retrospectives(id)` への FK、同一性の一意制約、status の CHECK 4 値）

## 影響範囲

- releaseManagement モジュール内の追加と変更だけ。既存のレトロスペクティブの記録・参照 API と、既存の役割判定の振る舞いは変えていない
- releaseManagement は他事業領域の型・テーブルを参照しない（スプリント・役割は既存の spi ポート経由）。productDiscovery・sprintExecution・frontend・api-gateway は変えていない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ImprovementActionStatusTest` | small | 状態のコード値 4 つと日本語ラベル |
| `ImprovementActionTest` | small | `record` の値・初期状態 NOT_STARTED・作成日時と更新日時、空白の拒否、null 引数、文字数の境界（内容 1000、アクション名・担当者 255） |
| `RecordImprovementActionCommandServiceTest` | small | 保存する値、権限をレトロスペクティブのスプリントのプロダクトで SM または開発者として判定すること、保存の後に 1 回だけ発行すること、イベントの属性、404・404・403・409 の判定順、一意制約違反の 409 への変換、拒否したときに保存も発行もしないこと |
| `ImprovementActionCommandControllerTest` | small | 201 の応答、コマンドへの受け渡し、400（必須・空白・最大長・期限・ID・壊れた JSON）、404・403・409、problem+json |
| `ImprovementActionMigrationTest` | small | ファイル名とバージョン、`retrospectives(id)` だけへの FK、列定義と定数の一致、期限、同一性の一意制約、status の CHECK 4 値、監査列、version |
| `RecordImprovementActionMediumTest` | medium | 実 DB の行、イベントの受信、SM・開発者は 201、PO・チーム外・チームなしは 403、存在しないレトロスペクティブ・削除済みスプリントのレトロスペクティブは 404、内容 1000 文字の境界と 1001 文字の 400、担当者の空白の 400、同一性（同じ組は 409、期限違い・別レトロスペクティブは 201）、一意制約 |

## テスト結果

- small: `./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が成功（771 件＝既存 714 件＋新規 57 件、失敗 0）
- small 全体: `./gradlew :backend:test` が成功（5664 件、失敗 0、スキップ 1。スキップは既存の `ModulithTest.createModulithsDocumentation` の `@Disabled`）。`ArchitectureTest`・`ModulithTest` を含む
- medium: `./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.internal.RecordImprovementActionMediumTest' --tests 'undecided.agiloom.releaseManagement.internal.RecordRetrospectiveMediumTest'` が成功（新規 15 件、既存 16 件、失敗 0）
- medium 全体（releaseManagement）: `./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*'` が成功（22 クラス 244 件、失敗 0）
- Flyway の DDL: 使い捨ての PostgreSQL 16 コンテナに `V20261220100000` と `V20261221100000` を適用できた。version の既定値は 0。同じ組の 2 行目は `uk_improvement_actions_identity`、存在しない retrospective_id は FK、未知の状態値は CHECK、1001 文字の内容は `VARCHAR(1000)` で拒否され、期限だけが違う行は登録できた

## 未対応・確認事項

- 画面 SCR-026 と、基本フロー1・2・6 の画面操作は作らない（R12）
- 改善アクションの更新（UC-AD-020）・参照（UC-AD-021）は作らない（別の UC）
- EVT-AD-012 の処理フローにある「担当者に通知」は、対応する UC がなく UC-AD-019 の後置条件にもないため作らない
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
