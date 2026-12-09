# Issue #1065 UC-SP-005 Sprint Goalを更新する 実装計画

## 対象

- UC-SP-005「Sprint Goalを更新する」（RDRA: AG-04 スプリント実行、BUC-SP-01、ACT-02／03／04、SCR-014）
- 更新対象は INF-SP-02 Sprint Goal。更新後に EVT-SP-004「Sprint Goalが更新された」を発行する
- 入力はスプリントの目的（必須、500 文字以内）と関連項目（任意）

## 前提

- origin/develop を基点にする（#1064 UC-SP-004 はマージ済み）
- #1064 で確定した仕様を前提にする：`spi/SprintGoal`（Snowflake ID、version 列による楽観ロック、
  定数 `GOAL_DESCRIPTION_MAX_LENGTH = 500`・`RELATED_ITEMS_MAX_LENGTH = 2000`）、
  テーブル `undecided_ag.sprint_goals`（V20261209130000、sprint_id 一意）、
  `SetSprintGoalCommandService`、`POST /api/v1/sprints/{sprintId}/goal`、`SprintGoalExceptionHandler`
- 更新系の型は #850（UC-DIS-015 ステークホルダーを更新する）に倣う

## 調査結果（2026-12-09）

- UC-SP-005: 前置条件「Sprint Goal（INF-SP-02）が既に存在すること」。基本フロー 4「スプリントの目的を修正する」。
  代替フロー 4a「必須項目が未入力の場合はエラー」。制約 1「目的は必須」、制約 2「目的は500文字以内」。後置条件で EVT-SP-004 を発行
- `SprintGoal#update(goalDescription, relatedItems, now)` は既にある（呼び出し元は無い）。relatedItems に @Nullable が無い
- 状態を持たない情報のため、状態遷移の制約は無い
- DB 変更は不要（version・updated_at 列は #1064 で作成済み）

### RDRA 資料間の食い違い

| 論点 | 資料ごとの記述 | 採用 |
|------|----------------|------|
| 目的の最大長 | UC-SP-005 制約 2: 500 文字／EVT-SP-004 属性一覧: 2000 文字 | 500（#1064 と同じ定数。項目辞書に AG-04 の定義が無いため UC を採る） |
| 目的の必須性 | UC 制約 1: 必須／EVT-SP-004: 必須 | 必須（UC が正） |
| 関連項目 | EVT-SP-004 属性一覧: 任意の文字列。上限の記載なし | 任意・2000 文字（#1064 と同じ定数） |
| 更新理由 | イベント定義（Sprint Goalが更新された.md）のみ「更新理由（任意）」がある。属性一覧・UC には無い | 持たない（UC の入力に無い） |
| updated_by（更新者） | EVT-SP-004 属性一覧は必須 | 持たない（#1064 判断 6 と同じ。認証ユーザーの受け渡しが未整備） |
| テーブル構造 | 物理データモデルは AG-01 のみで Sprint Goal の定義が無い | #1064 で作成した sprint_goals をそのまま使う |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | API は `PUT /api/v1/sprints/{sprintId}/goal`。目的・関連項目を全項目更新する（関連項目を省略／null にすると消える）。応答は 200 で再読込した `SprintGoalResponse` | 指示（PUT で全項目更新）。Sprint Goal はスプリントと 1 対 1 で、設定 API と同じリソースを指す |
| 2 | スプリントが存在しない・論理削除済み、または Sprint Goal が未設定（論理削除済みを含む）の場合は EntityNotFoundException → 404 | UC 前置条件・EVT-SP-004 制約 2。指示「存在しなければ 404」 |
| 3 | 入力検証は設定時と同じ（目的は必須・空白のみ不可・500 文字以内、関連項目は任意・指定するなら空白のみ不可・2000 文字以内）。違反は IllegalArgumentException／Bean Validation → 400 | UC 制約 1・2、#1064 判断 2・3 |
| 4 | イベント `SprintGoalUpdated`（sprintGoalId, sprintId, goalDescription, relatedItems, occurredAt）を spi に置き、保存後に発行する | EVT-SP-004。属性は設定イベント SprintGoalSet に揃える |
| 5 | 作成日時は変えず、更新日時を Clock 由来の現在日時にする | 指示（java.time と Clock） |
| 6 | 楽観ロックの version はクライアントから受け取らない（既存の更新 API と同じ）。同時更新で OptimisticLockingFailureException が起きた場合は 409 の Problem Details にする | AGENTS.md の排他制御規約、requirementBacklog の各 ExceptionHandler の先例 |
| 7 | `SprintGoal#update` の relatedItems に @Nullable を付ける | 関連項目は任意 |

## Tidy First

- `SetSprintGoalCommandService` の入力検証（目的の必須・最大長、関連項目の空白・最大長）をパッケージプライベートの
  `SprintGoalInputs` に抽出する。更新サービスと共用するため（振る舞いは変えない。refactor コミット）

## 実装内容

- spi: `SprintGoalUpdated`、`SprintGoal#update` の @Nullable
- internal/command: `UpdateSprintGoalCommand`（@Data @Builder）、`UpdateSprintGoalCommandService`
  （入力検証→IAE、スプリント不在・削除済み・Goal 未設定→EntityNotFoundException、Clock・ApplicationEventPublisher）
- internal/presentation: `UpdateSprintGoalRequest`（@NotBlank／@Size）、`SprintGoalCommandController` に PUT、
  `SprintGoalExceptionHandler` に OptimisticLockingFailureException → 409

## テスト（TDD、アサーションは AssertJ のみ）

- small: `UpdateSprintGoalCommandServiceTest`（全項目更新・関連項目の消去・作成日時不変・更新日時更新・イベント発行・
  必須／空白／最大長の境界・スプリント不在／削除済み・Goal 未設定／削除済み）
- small: `SprintGoalCommandControllerTest` に PUT のケース（200・400・404・409 の Problem Details）
- medium: `UpdateSprintGoalMediumTest`（Testcontainers で更新の永続化・version の加算・イベント発行・Goal 未設定で 404 相当）

## 検証

- small ＋ medium（`--tests '*SprintGoal*'`）、backend small 全体（`./gradlew :backend:test`）

## 残課題

- EVT-SP-004 の updated_by（更新者）と更新権限（PO・SM のみ）の付与（認証ユーザーの受け渡し方の決定が必要）
- EVT-SP-004 の後続処理（アクティビティ記録・通知）は UC-SP-013 等で扱う
- 項目辞書・物理データモデルへの AG-04（Sprint Goal）の追記
