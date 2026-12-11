# Issue #1084 UC-SR-003 Review参加者を登録する 実装計画

## 対象

- UC-SR-003「Review参加者を登録する」（RDRA: AG-06 成果適応、BUC-LR-01、ACT-02/03）
- 開始済みの Sprint Review（INF-SR-01）に Review 参加者（INF-SR-02: 参加者名・役割）を登録し、参加者ごとに EVT-SR-003「Review参加者が登録された」を発行する
- 制約1: Scrum Team は必須参加者。制約2: 役割を正しく設定する
- 代替フロー 2a（既存の従業員を選択）、2b（新しい参加者を入力して追加）

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-003 Review参加者を登録する.md`
- #1082（開始）・#1083（準備）の `SprintReview` エンティティ、API、例外ハンドラを土台にする
- AG-06 は SR 系（成果適応）の定義に従う（UC-SR-003・INF-SR-02・EVT-SR-003 はいずれも SR 系）
- PO/SM・メンバーの正本は `productDiscovery/spi/ScrumTeam.java`

## クエリかコマンドか

コマンドパターンとする。`sprint_reviews.attendees`・`updated_at`・`version` を更新し、イベントを発行するため。登録結果の参照は既存のクエリ（`GET /api/v1/sprints/{sprintId}/sprint-review`）の応答に participants を追加して返す。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 → 物理データモデル → UC 本文 → EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| 1 | 参加者の保存先 | 既存列 `sprint_reviews.attendees`（TEXT、JSON）に保存する。子テーブル・マイグレーションは追加しない | 物理データモデル 21 節に `attendees TEXT NULL 参加者リスト（JSON）` があり、DDL（`V20261210140000__add_sprint_reviews_table.sql`）で作成済み |
| 2 | 参加者名の長さ | 必須・最大 100 文字。定数 `ReviewParticipant.NAME_MAX_LENGTH = 100` | 項目辞書に SR 系の定義がないため、項目辞書の「氏名 VARCHAR(100)」と `Stakeholder.NAME_MAX_LENGTH` に合わせた設計判断。EVT-SR-003 の 255 は正本にしない |
| 3 | 役割 | `PRODUCT_OWNER`・`SCRUM_MASTER`・`DEVELOPER`・`STAKEHOLDER` の 4 区分。必須。JSON にはコード値を保存する（ADR-003） | UC 基本フロー3、INF-SR-02 属性4。EVT-SR-003 の「任意・最大100」は正本にしない |
| 4 | 参加状況（INF-SR-02 属性5） | 扱わない | UC-SR-003 に入力項目がない |
| 5 | 同一性 | 同じ Sprint Review の中で参加者名を重複させない（400） | INF-SR-02 の同一性は「SprintReviewID と参加者名の組み合わせ」 |
| 6 | 登録できる状態 | 準備中（PREPARING）・準備完了（PREPARED）。それ以外は 409 | 入口は SR-02（準備画面）で、UC-SR-002 基本フロー7 から呼ばれる |
| 7 | 権限 | 対象 Sprint のチームの PO・SM 以外は 403 | UC の関連アクターが ACT-02（PO）・ACT-03（SM） |
| 8 | 代替フロー 2a の候補一覧 | 新しい API は作らない | 既存の Product 参照 API がチーム構成を返す |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| 登録方式 | 追加型。登録済みの参加者は残し、制約1は登録済みと今回分を合わせて判定する | UC は「登録」だけを定義し、削除・変更を定義していない |
| 制約1 | 登録後の参加者の従業員 ID に、チームの PO・SM（割り当てがある場合）とメンバー全員が含まれなければ 400。不足する ID を昇順でメッセージに示す。従業員 ID のない参加者は必須参加者を満たさない | Scrum Team は名前を持たない（`ScrumTeam` はメンバーの ID だけを持つ）ため、システムが自動では登録できない |
| 制約2 | PO の従業員は PRODUCT_OWNER、SM の従業員は SCRUM_MASTER（PO と SM が同じ従業員ならどちらでもよい）、その他のメンバーは DEVELOPER、チーム外の従業員と従業員 ID のない参加者は STAKEHOLDER。PO・SM を先に判定する | メンバーリストに PO・SM が含まれる登録があるため |
| 従業員の重複 | 同じ従業員 ID は、リクエスト内でも登録済みの参加者との間でも 400 | 同じ人の二重登録を防ぐ |
| チーム構成の取得 | 新しいポート `ReviewScrumTeamQuery`（outcomeAdaptation.spi）を productDiscovery 側の `ReviewScrumTeamQueryImpl` で実装する。チームが見つからなければ 404 | 制約1・2 にはチーム全体の構成が必要で、真偽値を返す `ScrumTeamRoleCheck` では足りない。#1082・#1083 のポートと同じ依存の向き |
| JSON 変換 | `ReviewParticipant.ReviewParticipantListConverter`（autoApply なし）で明示的に読み書きする。ID は数値、役割はコード値、登録日時は ISO 形式。NULL・空白は空のリストとして読み、空のリストは NULL として書く（参加者のいない行は従来どおり NULL のまま）。壊れた JSON は `PersistenceException` にし、400・409 に変換される例外にはしない | 参加者を登録していない行の値を変えない。壊れたデータを入力エラーや状態不整合として利用者に返さない |
| 判定順 | Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ チーム構成の取得（404）→ 照合（400）→ ID 採番・登録 → 保存 → 参加者ごとのイベント発行 | #1083 と同じ。権限のない操作者に状態を明かさず、状態が不整合なら入力を照合しない |
| 排他 | 新しいリストを代入して変更を検出させ、`version` で楽観ロックする（競合は既存ハンドラで 409） | 同時登録で一方の更新が失われないようにする |
| EVT-SR-003 | `ReviewParticipantRegistered(participantId, sprintReviewId, sprintId, name, role, registeredBy, registeredAt)` を今回追加した参加者 1 件ごとに発行する | EVT-SR-003 の participantId は 1 件分 |

## モジュール外の変更

- `productDiscovery.internal.ReviewScrumTeamQueryImpl`（新規）: チーム構成の正本を持つ productDiscovery にポートの実装を置く。`ScrumTeamRoleCheckImpl` と同じ形で、依存は productDiscovery.internal → outcomeAdaptation.spi の一方向。

## Tidy First（振る舞い・例外の型・メッセージを変えない整理）

1. Sprint を取得し、なければ `EntityNotFoundException("Sprint not found: " + id)` にする処理を `SprintReviewCommandSupport.requireTargetSprint` に共通化する（開始・準備で重複していた）
2. Sprint の Sprint Review を取得し、なければ `EntityNotFoundException("Sprint Review not found for sprint: " + id)` にする処理を `SprintReviewCommandSupport.requireSprintReview` に取り出す（準備）
3. PO・SM の権限検査を、操作名を引数に取る `SprintReviewCommandSupport.requireProductOwnerOrScrumMaster` にする（開始。既存のメッセージを保つ）

新しいサービスでも 3 つを再利用する。確認は既存の `StartSprintReviewCommandServiceTest`・`PrepareSprintReviewCommandServiceTest` と medium テストが変更なしで通ること。

## 実装内容

- spi: `ReviewParticipant`（record、`NAME_MAX_LENGTH`、入れ子の変換処理）、`ReviewParticipantRole`、`ReviewParticipantRegistered`、`ReviewScrumTeam`、`ReviewScrumTeamQuery`。`SprintReview` に participants（`attendees` 列）、`registerParticipants`、`requireParticipantsRegistrable` を追加
- internal: `RegisterReviewParticipantsCommand`、`RegisterReviewParticipantsCommandService`、`RegisterReviewParticipantsRequest`、`SprintReviewCommandSupport`。`SprintReviewCommandController` に `POST /api/v1/sprints/{sprintId}/sprint-review/participants`、`SprintReviewResponse` の末尾に participants を追加。権限例外・例外ハンドラ・コントローラの Javadoc に UC-SR-003 を追記
- productDiscovery.internal: `ReviewScrumTeamQueryImpl`

## テスト（アサーションは AssertJ）

- small: `ReviewParticipantTest`、`SprintReviewTest`、`RegisterReviewParticipantsCommandServiceTest`、`SprintReviewCommandControllerTest`、`SprintReviewQueryControllerTest`、`ReviewScrumTeamQueryImplTest`
- medium: `RegisterReviewParticipantsMediumTest`（attendees への保存、参照 API、イベント受信、403・400・404、追加登録、楽観ロック）

## スコープ外

| 項目 | 理由 |
|------|------|
| 画面 SR-02 | 本 Issue はバックエンドのみ（#1082・#1083 と同じ）。完了は 200 の応答で返す |
| 参加状況の入力 | UC-SR-003 に入力項目がない |
| 参加者の削除・変更 | UC に定義がない |
| 代替フロー 2a の候補一覧の新しい API | 既存の Product 参照 API がチーム構成を返す |

## 残課題

- 参加者の削除・変更が必要になった場合は、別の UC として定義してから対応する
