# Issue #854 UC-DIS-019 ユーザージャーニーを作成する 実装計画

## 対象

- UC-DIS-019「ユーザージャーニーを作成する」（RDRA: AG-01 プロダクトディスカバリー、BUC-DIS-04、ACT-02）
- 作成対象は INF-DIS-08 ユーザージャーニー。作成後に EVT-DIS-014「ユーザージャーニーが作成された」を発行する
- 入力は行動・課題・感情・機会（UC 基本フロー 3）。行動・課題は必須、各項目 1000 文字以内（UC 制約 1・2）

## 調査結果（2026-12-09）

- productDiscovery にユーザージャーニーのコードは存在しない（新規集約）。ペルソナ（#852、undecided_ag.personas）は develop にマージ済み
- 先例: #839 Product Goal 作成、#845 仮説作成、#848 要望登録（多対1の親を ID で参照し、同一スキーマ内で FK）
- RDRA 資料間の食い違い:
  - 項目: 項目辞書 2.11・物理データモデル・INF-DIS-11 は title／scene／action／problem／emotion／opportunity。SCR-006・EVT-DIS-014 属性一覧はフェーズ／タッチポイント／ペインポイント／作成者
  - ペルソナとの関連: 物理データモデルは user_journey.persona_id NOT NULL の FK。INF-DIS-08／INF-DIS-11 も多対1、SCR-006・EVT-DIS-014 もペルソナ必須。UC の入力項目には無い
  - 行動・課題の必須性: UC 制約 1 は必須。項目辞書・物理データモデル・INF-DIS-08 は任意（INF-DIS-11 は action のみ必須）
  - 最大長: UC 制約 2 は各項目 1000。項目辞書は title 200／scene 200／emotion 100、action・problem・opportunity は TEXT 無制限（TEXT 上限は辞書の未確定 #2）。SCR-006 は名前 255、EVT-DIS-014 は 500
  - 感情: 項目辞書は VARCHAR(100) の自由記述（CS-FREE）。SCR-006 は 5 段階の選択
  - 状態: INF-DIS-08 は 下書き／確定／更新中。INF-DIS-11・物理データモデル・条件一覧・ステート一覧には状態が無い
  - version 列: 物理データモデルにあるが、productDiscovery の先例エンティティは @Version を持たない

## 設計判断

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | ペルソナとの関連は personaId 必須の多対1。同一スキーマ内で personas(id) へ FK。存在しないペルソナ ID は EntityNotFoundException → 404 | 物理データモデル（テーブル構造の正）・INF-DIS-08。#848 要望→課題と同じ扱い |
| 2 | ジャーニー名（title）は必須・最大 200 文字 | 項目辞書 2.11（桁数の正）・INF-DIS-08 |
| 3 | 場面（scene）は任意・最大 200 文字 | 項目辞書 2.11 |
| 4 | 行動（action）・課題（problem）は必須・最大 1000 文字をアプリ側で検証（DB 列は TEXT NOT NULL） | 必須性は UC 制約 1 を正とする（#845／#848 と同じ方針）。上限は項目辞書が未確定（TEXT）のため UC 制約 2 |
| 5 | 感情（emotion）は任意・最大 100 文字の自由記述 | 項目辞書 2.11（VARCHAR(100)、CS-FREE）。SCR-006 の 5 段階選択は値集合が他資料と揃わないため採らない |
| 6 | 機会（opportunity）は任意・最大 1000 文字をアプリ側で検証（DB 列は TEXT） | 項目辞書（TEXT）＋UC 制約 2 |
| 7 | 任意項目の空文字・空白のみは null に正規化する | 項目辞書 未確定 #1 の仮置き（空文字不可）。先例と同じ |
| 8 | 状態は持たない | 物理データモデル（テーブル構造の正）・INF-DIS-11・条件一覧に状態が無い |
| 9 | フェーズ・タッチポイント・作成者は持たない | 物理データモデル・項目辞書に列が無い（SCR-006／EVT-DIS-014 のみの項目） |
| 10 | イベント UserJourneyCreated(userJourneyId, personaId, title, scene, action, problem, emotion, opportunity, occurredAt) | #1〜#9 と整合させる |

- 名前: エンティティ `spi/UserJourney`、イベント `spi/UserJourneyCreated`。テーブルは先例に倣い複数形 `undecided_ag.user_journeys`（version 列なし）
- 長さ制約は UserJourney の定数（TITLE_MAX_LENGTH=200、SCENE_MAX_LENGTH=200、ACTION_MAX_LENGTH=1000、PROBLEM_MAX_LENGTH=1000、EMOTION_MAX_LENGTH=100、OPPORTUNITY_MAX_LENGTH=1000）を単一の情報源とする（ADR-002）
- @Version は付けない（先例 Issue／Hypothesis／Request と同じ。更新 UC で必要になれば追加）
- 参照系は対象外。コマンドコントローラが作成結果を返すため UserJourneyQueryService#findById のみ用意する
- フロントエンドは対象外
- 項目辞書・物理データモデルへの反映（action／problem の必須化・1000 上限）は本 Issue では行わず、別途の資料更新で追随させる

## Tidy First

- command パッケージの `CommandPreconditions` に「必須テキスト（空白のみ不可・最大長）」`checkRequiredText` と「任意テキスト（空白は null に正規化・最大長）」`normalizeOptionalText` を追加し、既存の同型コード（RegisterRequestCommandService の content／submitter、HypothesisInputs の verificationMethod）を置き換える。IssueInputs は独自に同名ヘルパを持つため本 Issue では触れない。振る舞いは変えない（既存テストで担保）

## 実装内容

- spi: UserJourney、UserJourneyCreated
- internal: UserJourneyRepository、command/CreateUserJourneyCommand・CreateUserJourneyCommandService、query/UserJourneyQueryService、presentation/CreateUserJourneyRequest・UserJourneyResponse・UserJourneyResponseConverter・UserJourneyCommandController・UserJourneyExceptionHandler（IAE→400、EntityNotFoundException→404、RFC 9457）
- API: POST /api/v1/user-journeys → 200 + UserJourneyResponse
- Flyway: ag/V20261209100000__add_user_journeys_table.sql（FK fk_user_journeys_persona、インデックス idx_user_journeys_persona_id）

## テスト（TDD、AssertJ）

- small: CreateUserJourneyCommandServiceTest（全項目保存・任意項目省略／空白→null・イベント発行・ペルソナID必須・ペルソナ不存在・ジャーニー名／行動／課題必須・各項目の最大長境界）
- medium: UserJourneyMediumTest（保存と参照、イベント発行、ペルソナ不存在）、UserJourneyCommandEndpointMediumTest（POST 200・バリデーション 400・ペルソナ不存在 404）

## 検証

- 対象 small／medium、backend small 全体（`:backend:test`）。マイグレーションは Testcontainers の PostgreSQL に適用して確認
