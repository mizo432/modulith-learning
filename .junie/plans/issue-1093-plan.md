# Issue #1093 UC-SR-012 Reviewの決定事項を記録する 実装計画

## 対象

- UC-SR-012「Reviewの決定事項を記録する」（RDRA: AG-06 成果適応の UC-SR 系、BUC-LR-01、アクター ACT-02 PO・ACT-03 SM）
- 開催中の Sprint Review で、決定事項・決定理由・議論内容と、継続確認事項（担当者・期限は任意）を記録する
- 後置条件: Review決定事項（INF-SR-08）と Reviewアクション（INF-SR-09）を保存し、EVT-SR-012 を発行する

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-012 Reviewの決定事項を記録する.md`
- AG-06 は SR 系（成果適応）の定義に従う。UC-MF 系（成果計測・フィードバック適応）では、決定事項の記録が UC-MF-003「Sprint Reviewを完了する」の中に完了への遷移と一緒に定義されているが、spec が UC-SR-012 を名指ししているため SR 系を正本にする
- spec は「#1082〜#1092 実装済み」を前提にしているが、#1092（コミット `b90a1a84e`）はこの作業ツリーの HEAD に入っていない（`git merge-base --is-ancestor b90a1a84e HEAD` は notancestor）。UC-SR-012 は UC-SR-011 に依存しないので実装は進める。統合時に `SprintReviewCommandController`・`SprintReviewQueryService`・両者のテスト・`SprintReviewExceptionHandler`・`SprintReviewPermissionDeniedException` で競合を解消する必要がある
- spec は計画の置き場を「docs 配下（既存の計画置き場）」としているが、既存の計画（#1064〜#1091）は `.junie/plans/` にあり、docs 配下に計画ファイルはないため、ここに置く

## 進め方と順序の記録

- このワークフロー（takt の development-core）では、テストを書く工程（write_tests）が実装工程より先にあり、テスト工程ではプロダクションコードを編集できない。そのため、失敗するテストの作成と Red の確認は Tidy First より前に行った（spec「進め方」の 2 と 3 の順序と異なる）
- Tidy First の確認は、Red のテストを作業ツリーから外し（新規テスト 4 ファイルを削除し、変更した既存テスト 3 ファイルを HEAD の内容に戻し）、整理の前と同じテストコードで outcomeAdaptation の small テストを実行して行った。このとき退避用のコピーの作成に失敗していたため、Red のテストは write_tests 工程で書いた内容と同じものを作り直した。作り直した後の `compileTestJava` は、write_tests 工程と同じく 101 件のコンパイルエラー（ファイルごとの件数も同じ）で失敗し、既存テスト 3 ファイルの差分の行数（追加 280・60・28 行）も同じだった
- Red の証拠: `./gradlew :backend:compileTestJava` が 101 件のコンパイルエラーで失敗した。見つからないシンボルは `ReviewDecision`、`ReviewAction`、`ReviewDecisionRecorded`、`RecordReviewDecisionCommand`（と `.Action`）、`RecordReviewDecisionCommandService`、`ReviewDecisionRepository`、`SprintReviewQueryService#findDecisionById`、`SprintReview#requireDecisionRecordable` だけだった

## Tidy First（振る舞いを変えない整理、1回）

1. `SprintReview` の `requireDemonstrable`（UC-SR-006）と `requireFeedbackRecordable`（UC-SR-007）に同じ形で書かれていた「開催中（IN_PROGRESS）か」の検査を、private メソッド `requireInProgress(String what)` に抽出した。例外の型（`IllegalStateException`）とメッセージ（`"<what> while the Sprint Review is in progress: sprint <id> is <status>"`）は一字も変えていない。UC-SR-012 の `requireDecisionRecordable` も同じ検査を使うため

整理の後、テストコードを HEAD のままにした作業ツリーで、outcomeAdaptation の small テスト（`./gradlew :backend:test --tests 'undecided.agiloom.outcomeAdaptation.*'`、29 クラス・670 件）を実行し、すべて成功した。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | 保存先 | 新しいテーブル `undecided_ag.sprint_review_decisions` と `undecided_ag.sprint_review_actions`。FK は同じスキーマの表（`sprint_reviews`・`sprint_review_decisions`）だけに張る | 物理データモデル（21. sprint_reviews）にも項目辞書（AG-01 だけ）にも、決定事項・アクションの表や列はない。AGENTS.md（FK はモジュール内に閉じる） |
| R2 | 決定事項・決定理由・議論内容・確認事項の長さ | TEXT で上限なし。決定事項・決定理由・確認事項は必須で、空白だけの値は 400。議論内容は任意 | 項目辞書の本文系（TEXT 無制限）に合わせる。EVT-SR-012 と SR-03 画面の「決定事項 1000 文字」「議論内容 2000 文字」は正本にしない（#1088・#1091 と同じ判断） |
| R3 | 決定理由の必須性 | 必須 | UC-SR-012 制約1、INF-SR-08 #4。EVT-SR-012 の属性一覧に決定理由はないが、正本にしない |
| R4 | 担当者・期限の必須性 | 任意 | UC-SR-012 基本フロー5「担当者や期限を設定する（任意）」を、INF-SR-09 #4・#5 の「必須」より優先した |
| R5 | 担当者の型と長さ | 氏名の文字列、VARCHAR(100)（`ReviewAction.ASSIGNEE_MAX_LENGTH`） | INF-SR-09 #4「担当者の名前」。長さは項目辞書の氏名 VARCHAR(100) に合わせる（`ReviewFeedback.SPEAKER_MAX_LENGTH` と同じ前例） |
| R6 | 期限の型 | DATE（`LocalDate`）。値の範囲は制約しない | INF-SR-09 #5 Date。UC に範囲の定めはない |
| R7 | Reviewアクションの状態（INF-SR-09 #6） | 持たない | 取りうる値と遷移がどこにも定義されていない（ステート一覧・ステートマシン図にない）。状態を変える UC もない。値を作ると ADR-003 の区分値を捏造することになる |
| R8 | 更新日時（INF-SR-08 #6、INF-SR-09 #8） | 持たない | UC-SR-012 に更新する操作がない |
| R9 | 議論内容の保存先 | 決定事項の行の任意列 `discussion`。INF-SR-10 Review議論のテーブルは作らない | UC-SR-012 の関連情報は INF-SR-08・09 だけ。EVT-SR-012 では議論内容が決定事項と同じイベントの属性になっている |
| R10 | イベントの属性 | 決定事項 ID、Sprint Review ID、Sprint ID、決定事項、決定理由、議論内容（任意）、継続確認事項の一覧（アクション ID・確認事項・担当者・期限）、記録した従業員、記録日時 | EVT-SR-012 の属性に、既存の EVT-SR-007・010 と同じく Sprint ID と記録者を加えた。決定理由（制約1）と、他モジュールから参照するための継続確認事項（制約2、モジュール跨ぎはイベント連携のみ）も加えた |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `POST /api/v1/sprints/{sprintId}/sprint-review/decisions`。200 と `ReviewDecisionResponse`（ID は文字列、期限は ISO 日付） | 既存のコマンド API と同じく 200 を返す。既存の `SprintReviewCommandController` に置き、`SprintReviewExceptionHandler` の Problem Details（RFC 9457）を適用する |
| 1 回の記録単位 | 1 回のリクエストで決定事項 1 件と、その継続確認事項（0 件以上）を保存する。複数件はリクエストを繰り返す | 代替フロー2a「決定事項を順に追加する／各決定事項を保存する」 |
| 集約 | `ReviewDecision` を集約ルートにし、`ReviewAction` を子エンティティにする（cascade、`decision_id`、入力順は `action_order`）。Sprint Review とは別の集約にし、`sprint_review_id` で参照する | 1 つのトランザクションで保存できる。開催中に追記しても Sprint Review の version を競合させない（ReviewFeedback と同じ理由）。アクションは独自 ID を持つリソース（INF-SR-09）。`decision_id` は INF-SR-09 にない列だが、どの決定事項から出た確認事項かを追跡するために持つ |
| 権限 | 対象チームの PO・SM（`ScrumTeamRoleCheck.isProductOwnerOrScrumMaster`）。それ以外は 403。STAKEHOLDER の参加者も記録できない | UC-SR-012 の関連アクターは ACT-02・ACT-03 だけ |
| 状態 | Sprint Review が開催中（IN_PROGRESS）のときだけ記録できる。それ以外は 409（`IllegalStateException`）。判定は enum 定数で行う | UC-SR-012 前置条件、spec「状態不整合は 409」、ADR-003 |
| 判定順 | Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ 入力の検証（400） | UC-SR-007 と同じ順。権限のない操作者に Review の状態を明かさない |
| 入力の検証 | Request の Bean Validation（必須・空白・担当者の最大文字数）に加え、`ReviewDecision.record`・`ReviewAction.create` でも必須・上限を検証する。期限の形式不正（JSON を読めない）は `SprintReviewExceptionHandler` で 400 の Problem Details にする | サービスを直接呼んだ場合も不変条件を守る。spec「不正な入力は 400」「エラーは RFC 9457」 |
| 日時 | `Clock` の現在時刻を 1 回だけ取り、決定事項の記録日時・全アクションの作成日時・イベントで同じ値を使う | spec「日時は java.time + Clock」 |

## 実装内容

- outcomeAdaptation.spi: `ReviewDecision`、`ReviewAction`、`ReviewDecisionRecorded`（新規）、`SprintReview#requireDecisionRecordable`（追加）と `requireInProgress`（Tidy First で抽出）
- outcomeAdaptation.internal: `ReviewDecisionRepository`、`RecordReviewDecisionCommand`、`RecordReviewDecisionRequest`、`RecordReviewDecisionCommandService`、`ReviewDecisionResponse`（新規）、`SprintReviewQueryService#findDecisionById`（追加）、`SprintReviewCommandController#recordReviewDecision`（追加）、`SprintReviewExceptionHandler`（JSON を読めない入力の 400 を追加）
- Flyway: `db/migration/ag/V20261212160000__add_sprint_review_decisions_tables.sql`（この作業ツリーの最新 `V20261212140000`、#1092 の `V20261212150000` と重複しない）

## 未対応・確認事項

- SR-03 Sprint Review実施画面（frontend）からの入口と完了メッセージ（基本フロー1・8）は実装していない。`frontend/src` には Sprint Review の API を呼ぶ箇所がまだない
- 決定事項・継続確認事項を参照する API は実装していない（UC-SR-013・014 の範囲）
- EVT-SR-012 を Sprint Planning・Retrospective 側で購読する処理は実装していない（他モジュールの変更になる。UC-SR-012 の後置条件はイベントの発行まで）
- Reviewアクションの状態（INF-SR-09 #6）は、取りうる値と遷移を定める RDRA の定義がないため持たない（R7）。後続の UC で必要になれば列の追加が必要
- #1092 との統合時の競合（前提を参照）

## テスト（アサーションは AssertJ）

- small: `ReviewDecisionTest`、`SprintReviewTest`（`requireDecisionRecordable`）、`ReviewDecisionMigrationTest`、`RecordReviewDecisionCommandServiceTest`（判定順・403・404・409・400、保存の後のイベント発行、Clock の時刻、ID の採番）、`SprintReviewCommandControllerTest`（応答の形、400・403・404・409、期限の形式不正）、`SprintReviewQueryServiceTest`（`findDecisionById`）
- medium: `RecordReviewDecisionMediumTest`（実際の ScrumTeam・Sprint、2 つのテーブルへの保存と読み直し、EVT-SR-012 の受信、代替フロー2a・4a、PO と SM、403・409・404・400）

## 検証結果

- `./gradlew :backend:test --tests 'undecided.agiloom.outcomeAdaptation.*'`: 32 クラス・759 件、失敗 0
- `./gradlew :backend:mediumTest --tests 'undecided.agiloom.outcomeAdaptation.*'`（Testcontainers の PostgreSQL）: 11 クラス・107 件、失敗 0（`RecordReviewDecisionMediumTest` 11 件を含む）
- `./gradlew :backend:test`（全体の small テスト）: 710 クラス・3766 件、失敗 0、スキップ 1（`ModulithTest#createModulithsDocumentation` は既存の `@Disabled`。`ModulithTest#verifyPackageConformity` は成功）
