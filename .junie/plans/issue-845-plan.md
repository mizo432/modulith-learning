# Issue #845 UC-DIS-010 仮説を作成する 実装計画

## 対象

- UC-DIS-010「仮説を作成する」（RDRA: AG-01 プロダクトディスカバリー）
- 作成対象は INF-DIS-05 仮説。作成後に EVT-DIS-007「仮説が作成された」を発行する
- 前置条件「課題が既に存在すること」に従い、関連課題（UC-DIS-007 の Issue、#842 で develop にマージ済み）の存在を確認する

## 調査結果（2026-12-08）

- productDiscovery に仮説のコードは存在しない（新規集約）。#842 の課題登録、#839 の Product Goal 作成を先例とする
- RDRA 資料間の食い違い:
  - 仮説名の最大長: UC 制約・EVT-DIS-007 は 500 文字、項目辞書 2.5・物理データモデルは VARCHAR(200)
  - 検証方法: UC 制約・EVT-DIS-007 は必須、項目辞書・物理 DDL は任意 VARCHAR(200)（TEXT 化は項目辞書の未決定 #5）
  - 仮説内容: EVT-DIS-007 は必須 2000 文字、項目辞書は任意 TEXT、UC の入力項目には無い
  - 課題との関連: INF-DIS-13「仮説と課題」は多対多の対応表、物理データモデルは hypothesis.issue_id NOT NULL の多対1（対応表なし）
  - 作成時の状態: 項目辞書は初期値 UNVERIFIED、ステートマシン図・ステート一覧は UC-DIS-010 で 未検証→検証中
  - 状態名: INF-DIS-05 の 2 版（未検証／検証中／検証済み／棄却、新規／検証中／検証済み／却下）、ステートマシン図・物理データモデル・項目辞書は UNVERIFIED／VERIFYING／SUPPORTED／REFUTED
  - 作成者: EVT-DIS-007 は必須、物理データモデルに列なし

## 設計判断（コーディネーター承認済み 2026-12-08）

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | 仮説名（title）は必須・最大 200 文字 | 項目辞書 2.5・物理データモデル（#842 と同じく項目辞書を桁数の最終確定とする） |
| 2 | 検証方法（verificationMethod）は必須・最大 200 文字。DB 列も NOT NULL | 必須性は UC（正）の制約 1 と EVT-DIS-007、桁数は項目辞書 |
| 3 | 仮説内容（hypothesisContent）は任意・TEXT（最大長チェックなし）。空白のみ・空文字は null | 項目辞書・物理データモデル |
| 4 | 課題との関連は issue_id 必須の多対1。同一スキーマ内で issues(id) へ FK。存在しない課題 ID は EntityNotFoundException → 404 | 物理データモデル・論理データモデル。404 は Product Goal 作成（#839）の先例 |
| 5 | 作成時の状態は UNVERIFIED | 項目辞書の初期値（#842 と同じ方針） |
| 6 | 状態値は UNVERIFIED／VERIFYING／SUPPORTED／REFUTED | ステートマシン図・物理データモデル・項目辞書 |
| 7 | 作成者は持たない | 物理データモデルに列なし（#842 と同じ） |
| 8 | イベント HypothesisCreated(hypothesisId, issueId, title, hypothesisContent, verificationMethod, occurredAt) | #1〜#7 と整合させる |

- 名前: エンティティ `spi/Hypothesis`、状態 `spi/HypothesisStatus`、イベント `spi/HypothesisCreated`。テーブルは先例に倣い複数形 `undecided_ag.hypotheses`（status 列、version 列なし）
- 長さ制約は Hypothesis の定数（TITLE_MAX_LENGTH=200、VERIFICATION_METHOD_MAX_LENGTH=200）を単一の情報源とする（ADR-002）
- @Version は付けない（先例 Issue と同じ。更新 UC-DIS-011 で必要になれば追加）
- 参照系（UC-DIS-012）は対象外。コマンドコントローラが作成結果を返すため HypothesisQueryService#findById のみ用意する
- フロントエンドは対象外

## Tidy First

- command パッケージの各サービスに重複している `checkMaxLength`／`blankToNull` を、パッケージプライベートなヘルパ `CommandPreconditions` に抽出する（振る舞いは変えない）

## 実装内容

- spi: Hypothesis、HypothesisStatus、HypothesisCreated
- internal: HypothesisRepository、command/CreateHypothesisCommand・CreateHypothesisCommandService、query/HypothesisQueryService、presentation/CreateHypothesisRequest・HypothesisResponse・HypothesisResponseConverter・HypothesisCommandController・HypothesisExceptionHandler（IAE→400、EntityNotFoundException→404、RFC 9457）
- API: POST /api/v1/hypotheses → 200 + HypothesisResponse
- Flyway: ag/V20261208100000__add_hypotheses_table.sql（FK fk_hypotheses_issue、インデックス idx_hypotheses_issue_id）

## テスト（TDD、AssertJ）

- small: CreateHypothesisCommandServiceTest（全項目保存・状態 UNVERIFIED・仮説内容省略・イベント発行・仮説名必須・検証方法必須・課題ID必須・課題不存在・仮説名／検証方法 200 文字境界）
- medium: HypothesisMediumTest（保存と参照、イベント発行、FK）、HypothesisCommandEndpointMediumTest（POST 200・バリデーション 400・課題不存在 404）

## 検証

- 対象 small／medium、backend small 全体。マイグレーションは Testcontainers の PostgreSQL に適用して確認
