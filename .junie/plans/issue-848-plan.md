# Issue #848 UC-DIS-013 要望を登録する 実装計画

## 対象

- UC-DIS-013「要望を登録する」（RDRA: AG-01 プロダクトディスカバリー）
- 作成対象は INF-DIS-04 要望。登録後に EVT-DIS-009「要望が登録された」を発行する
- 入力は要望名・詳細・提出者（UC 基本フロー 3）。必須項目の未入力はエラー（代替フロー 3a）

## 調査結果（2026-12-08）

- productDiscovery に要望のコードは存在しない（新規集約）。#842 の課題登録（develop にマージ済み）、#845 の仮説作成（未マージ）を先例とする
- 別モジュール requirementBacklog の Feedback（INF-BL-03、undecided_ag.feedbacks）は業務領域の異なる別概念
- RDRA 資料間の食い違い:
  - 課題との関連: 物理データモデルは request.issue_id NOT NULL の FK（項目辞書 1.2 も外部キーは必須）。UC-DIS-013 の入力・前置条件には課題が無い
  - 詳細: UC 制約は必須・2000 文字以内（SCR-004・EVT-DIS-009 も 2000）。項目辞書 2.7 は内容（content）任意・TEXT 無制限（TEXT 上限は辞書の未確定 #2）。INF-DIS-04 は任意
  - 要望名の最大長: 項目辞書・物理データモデルは 200、EVT-DIS-009 は 500、SCR-004 は 255
  - 提出者: UC の入力項目、INF-DIS-04 は任意、SCR-004・EVT-DIS-009 は必須。項目辞書・物理データモデルには列が無い
  - 出所（source）: 項目辞書・物理データモデルにある（カテゴリー、ADR-004）。UC 入力に無く値集合も未確定
  - 提出日時（INF-DIS-04）、優先度・カテゴリ（EVT-DIS-009）: 物理データモデルに列なし
  - 登録時の状態: 項目辞書は初期値 NEW、ステート一覧は UC-DIS-013 で 新規→検討中
  - 状態値: ステートマシン図 New／Considering／Adopted／Rejected、物理データモデル・項目辞書は NEW／UNDER_REVIEW／ADOPTED／REJECTED

## 設計判断（コーディネーター承認済み 2026-12-08）

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | 課題との関連は issueId 必須の多対1。同一スキーマ内で issues(id) へ FK。存在しない課題 ID は EntityNotFoundException → 404 | 物理データモデル・項目辞書 1.2。#845 仮説と同じ扱い |
| 2 | 要望名（title）は必須・最大 200 文字 | 項目辞書 2.7・物理データモデル（桁数は項目辞書を正とする） |
| 3 | 詳細（content）は必須。最大 2000 文字をアプリ側で検証（DB 列は TEXT、定数 CONTENT_MAX_LENGTH=2000） | 必須性は UC（正）の制約 1（#845 と同じ方針）。上限は項目辞書が未確定のため UC 制約 2・SCR-004・EVT-DIS-009 が揃う 2000 |
| 4 | 提出者（submitter）は任意・最大 100 文字・氏名の自由記述。列を追加する。空白のみ・空文字は null | UC 入力項目・INF-DIS-04（任意）。桁と扱いは課題の reporter（項目辞書 2.4）に揃える |
| 5 | 出所（source）・提出日時・優先度・カテゴリは持たない（提出日時は created_at で代替） | UC 入力に無い。出所はカテゴリー値集合が未確定 |
| 6 | 登録時の状態は NEW | 項目辞書の初期値（#842／#845 と同じ方針） |
| 7 | 状態値は NEW／UNDER_REVIEW／ADOPTED／REJECTED | 物理データモデル・項目辞書 |
| 8 | イベント RequestRegistered(requestId, issueId, title, content, submitter, occurredAt) | #1〜#7 と整合させる |

- 名前: エンティティ `spi/Request`、状態 `spi/RequestStatus`、イベント `spi/RequestRegistered`。テーブルは先例に倣い複数形 `undecided_ag.requests`（status 列、version 列なし）
- 長さ制約は Request の定数（TITLE_MAX_LENGTH=200、CONTENT_MAX_LENGTH=2000、SUBMITTER_MAX_LENGTH=100）を単一の情報源とする（ADR-002）
- @Version は付けない（先例 Issue／Hypothesis と同じ。更新 UC で必要になれば追加）
- 参照系は対象外。コマンドコントローラが登録結果を返すため RequestQueryService#findById のみ用意する
- フロントエンドは対象外
- 項目辞書・物理データモデルへの反映（submitter 列追加、content の必須化・2000 上限）は本 Issue では行わず、別途の資料更新で追随させる

## Tidy First

- #845 の refactor コミット d54d02b1a（command パッケージの `checkMaxLength`／`blankToNull` を `CommandPreconditions` に抽出）を cherry-pick する。同一変更のため #845 マージ時の衝突を避けられる（コーディネーター承認済み）

## 実装内容

- spi: Request、RequestStatus、RequestRegistered
- internal: RequestRepository、command/RegisterRequestCommand・RegisterRequestCommandService、query/RequestQueryService、presentation/RegisterRequestRequest・RequestResponse・RequestResponseConverter・RequestCommandController・RequestExceptionHandler（IAE→400、EntityNotFoundException→404、RFC 9457）
- API: POST /api/v1/requests → 200 + RequestResponse
- Flyway: ag/V20261208120000__add_requests_table.sql（FK fk_requests_issue、インデックス idx_requests_issue_id）

## テスト（TDD、AssertJ）

- small: RegisterRequestCommandServiceTest（全項目保存・状態 NEW・提出者省略／空白→null・イベント発行・課題ID必須・課題不存在・要望名必須・詳細必須・要望名 200／詳細 2000／提出者 100 文字境界）
- medium: RequestMediumTest（保存と参照、イベント発行、課題不存在）、RequestCommandEndpointMediumTest（POST 200・バリデーション 400・課題不存在 404）

## 検証

- 対象 small／medium、backend small 全体。マイグレーションは Testcontainers の PostgreSQL に適用して確認
