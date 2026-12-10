# Issue #1073 UC-SP-015 インクリメントを完成確認する 実装計画

## 対象

- UC-SP-015「インクリメントを完成確認する」（RDRA: AG-04 スプリント実行、BUC-SP-05、ACT-04 開発チーム、SCR-015 操作9）
- 開発チームが Sprint Board で選んだ Sprint Backlog 項目（INF-SP-03）を完成の定義（DoD）と照合し、
  満たす場合は完了（DONE）に更新して EVT-SP-012「インクリメントが完成確認された」を発行する。満たさない場合はエラー（代替フロー4a）

## 前提

- 状態変更・イベント発行・例外処理・テスト構成は #1066（UC-SP-008 ボードを更新する）の
  `MoveSprintBacklogItemCommandService`／`SprintBoardCommandController`／`SprintBoardExceptionHandler` に倣う
- コントローラの分離と例外ハンドラの適用対象への追加は #1072 に倣う

## Command 側を選んだ根拠

- UC の基本フロー5と後置条件が「INF-SP-03 の状態更新」と「EVT-SP-012 の発行」を求めている。参照のみではないため、
  spec の判断基準に従い Command 側のパターン（CommandService＋CommandController＋Request）で実装する

## 調査結果（2026-12-10）

- 完成の定義（AG-05、INF-QL-01）は未実装。`undecided.agiloom.qualityVerification` には `package-info.java` しかない
- `TaskStatus#canTransitionTo` で DONE へ遷移できるのは IN_PROGRESS と IN_REVIEW のみ。`SprintBacklogItem#moveTo` が遷移を検証する
- `ActivityType` に完成確認用の定数は無い。`activities.activity_type` は VARCHAR(30) で CHECK 制約が無いため DB 変更は不要
- 項目辞書・物理データモデル（2_RDRASpec）に AG-04 の定義は無い

### RDRA 資料間の食い違い（spec の優先順位で解決）

| 論点 | 資料ごとの記述 | 採用 | 根拠 |
|------|----------------|------|------|
| 備考の最大長 | 項目辞書（1位）・物理データモデル（2位）に定義なし。EVT-SP-012 イベント属性一覧: 1000文字 | 1000文字（`IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH`） | 上位の正本に定義が無く、唯一の記述を採用。項目辞書への追記は残課題 |
| 実行するアクター | UC: ACT-04 開発チーム。EVT-SP-012 制約: PO または SM のみ | UC 定義（優先順位3）を採用。権限判定は残課題 | イベント属性一覧は項目定義の正本にしない（優先順位4）。チームメンバーの射影もモジュールに無い |
| アクティビティの記録 | UC に記述なし。EVT-SP-012 処理フロー2・SCR-015 に INF-SP-07 | 記録する（種別 `INCREMENT_CONFIRMED`）し、EVT-SP-016 を発行する | 矛盾ではなく補完。既存の記録系サービスはすべて EVT-SP-016 を発行している |
| 状態の値 | INF-SP-02: 3状態、SCR-015 と `TaskStatus`: 4状態 | 既存の4状態を維持 | #1066 の判断と同じ |

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | DoD 照合は、確認者が「DoD を満たした」と申告する `definitionOfDoneSatisfied`（必須の Boolean）で行う。true なら照合を通し、false なら代替フロー4a として 409 | AG-05 の DoD は未実装で、criteria も人が判断する自由記述。BUC-SP-05 でも確認作業は人の活動。モジュール跨ぎの直接参照は禁止（AGENTS.md） |
| 2 | 照合（基本フロー4）を先に、状態更新（基本フロー5）を後に行う。照合と遷移の検証は `SprintBacklogItem#confirmIncrement` が担い、完了への遷移は `moveTo` に委ねる | 遷移ルール（COND-SP-04）を迂回しない。失敗時に保存・記録・発行を起こさない |
| 3 | DoD を満たさない・完了へ遷移できない（TODO／DONE）は 409、入力不正は 400、スプリント・項目の不在／論理削除／別スプリント所属は 404。RFC 9457 | spec の共通規約。DoD 未充足は入力値の誤りではなく項目の状態の問題 |
| 4 | API は `POST /api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/increment-confirmation`。本文は `definitionOfDoneSatisfied`・`confirmationNotes`（任意）・`actorEmployeeId`（文字列）。200 で完了後の項目を返す | 既存のボード更新 API と同じ形 |
| 5 | 新しいコントローラ `IncrementConfirmationCommandController` を分け、`SprintBoardExceptionHandler` の適用対象に加える | 既存の `SprintBoardCommandController` とそのテストの組み立てを変えない（#1072 の先例） |
| 6 | 新しい状態や確認日時の列は追加しない | EVT-SP-012 処理フロー1は「状態を完了に更新」。履歴はロングタームイベントで担保する（AGENTS.md） |
| 7 | 日時は `LocalDateTime.now(clock)`。区分値の判定は enum 定数 | spec、ADR-003 |
| 8 | 備考の上限は定数で一元管理し、Request の `@Size` とサービスの検証、テストから参照する | ADR-002 |

## Tidy First

- 対象スプリントと Sprint Backlog項目を取得する規則（論理削除済みのスプリント・項目と別スプリント所属の項目は 404）を、
  パッケージプライベートの `internal/command/SprintBacklogItemLookup` に集約した（振る舞いは変えない）
  - `requireActiveSprint`（`Sprint not found: <id>`）と `requireItemInSprint`（`Sprint Backlog item not found: <id>`）。判定順はスプリント → 項目
  - 新規の `ConfirmIncrementCommandService` と、手本の `MoveSprintBacklogItemCommandService` がこれを使う。
    各サービスのコンストラクタ内で生成するため、コンストラクタのシグネチャと DI は変わらない
  - 振る舞いの固定: 両サービスの 404 テスト（5 条件）に例外メッセージの検証を加え、整理の前後で成功することを確認した
- `SendNotificationCommandService`（取得した Sprint を使う）と `DefineDependencyCommandService`（項目だけを 2 回取得する）は、
  取得の形が異なり今回の変更とも関係しないため移していない。共通化を広げる場合は後の整理で扱う
- 再利用する `SprintBacklogItem#moveTo`、`TaskStatus#canTransitionTo`、`SprintBacklogItemResponse.from`、
  `SprintBacklogItemQueryService#findById`、`SprintBoardExceptionHandler` はそのまま使える

## 実装内容

- spi: `IncrementConfirmed`（EVT-SP-012、定数 `CONFIRMATION_NOTES_MAX_LENGTH`）、`ActivityType.INCREMENT_CONFIRMED`、`SprintBacklogItem#confirmIncrement`
- internal/command: `ConfirmIncrementCommand`、`ConfirmIncrementCommandService`、`SprintBacklogItemLookup`（Tidy First）
- internal/presentation: `ConfirmIncrementRequest`、`IncrementConfirmationCommandController`、`SprintBoardExceptionHandler`（適用対象追加）
- DB 変更なし

## テスト（TDD、アサーションは AssertJ のみ）

- small: `SprintBacklogItemTest$ConfirmIncrementMethodTest`（完了、DoD 未充足、TODO／DONE からの拒否）
- small: `ConfirmIncrementCommandServiceTest`（完了・アクティビティ・イベント順序、備考の null／上限境界、409／404／400 系と副作用なし）
- small: `IncrementConfirmationCommandControllerTest`（200 と入力の受け渡し、400／404／409 の Problem Details）
- medium: `ConfirmIncrementEndpointMediumTest`（Testcontainers で API から DB・イベントまで）

## 検証

- small ＋ medium（対象クラス）、backend small 全体（`./gradlew :backend:test`）

## 残課題

- AG-05 の完成の定義（INF-QL-01）の実装と、それとの照合（現状は確認者の申告で照合する）
- 確認者の権限（EVT-SP-012 制約: PO・SM のみ）の判定
- UC-SP-008 で完了へ移動するときの DoD チェック（SCR-015 制約2）
- 項目辞書・物理データモデルへの AG-04 の追記
- フロントエンド（SCR-015）の実装
