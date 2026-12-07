# Issue #842 UC-DIS-007 課題を登録する 実装計画

## 対象

- UC-DIS-007「課題を登録する」（RDRA: AG-01 プロダクトディスカバリー）
- 作成対象は INF-DIS-03 課題、登録後に EVT-DIS-005「課題が登録された」を発行する

## 調査結果（2026-12-07）

- productDiscovery に課題のコードは存在しない（新規）。同一モジュールの Product Vision 作成（#836）を先例とする
- 別モジュール requirementBacklog に UC-BL-001「課題を登録する」（#813、spi/RegisteredIssue、テーブル undecided_ag.registered_issues）が実装済み
- RDRA 資料間の食い違い:
  - 属性: INF-DIS-03（課題名／詳細／影響度Enum）、02.属性/INF-DIS-04（title／background／impact／reporter）、課題属性一覧（project_id／reported_by UUID／description必須）、EVT-DIS-005（課題名500／説明2000／影響範囲1000／緊急度必須／提出者必須）
  - 初期状態: ステートマシン図・ステート一覧は 新規→調査中 のトリガーを UC-DIS-007 とする。項目辞書は初期値 NEW、INF-DIS-03 も UC-DIS-007 で「新規」
  - 状態値集合: INF-DIS-03 は 新規／調査中／解決／却下、INF-DIS-04 は 未着手／調査中／解決済み／却下、ステートマシン図・物理データモデルは NEW／INVESTIGATING／RESOLVED／ON_HOLD

## 設計判断（コーディネーター承認済み 2026-12-07）

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | requirementBacklog の RegisteredIssue とは別概念として、productDiscovery に別集約 Issue を新規作成する | 物理データモデルが DIS の課題を undecided_ag.issue として別定義している。業務領域が異なる |
| 2 | 属性は title（必須・200文字）、background（任意・TEXT）、impact（任意・TEXT）、reporter（任意・100文字・自由記述）。緊急度・優先度・project_id は持たない | 2_RDRASpec の物理データモデル・項目辞書（項目辞書は桁数の最終確定の場と自らを位置づけている） |
| 3 | 登録時の状態は NEW | 項目辞書（初期値 NEW）と INF-DIS-03（UC-DIS-007 で新規）の2資料が NEW を明記 |
| 4 | 状態値は NEW／INVESTIGATING／RESOLVED／ON_HOLD | ステートマシン図・物理データモデル・ビジネスルール |
| 5 | 他集約への参照は持たない（Product Vision／Goal との関連は資料上なし。仮説・要望側が issue_id を持つ） | 物理データモデル・論理データモデル |
| 6 | イベント IssueRegistered(issueId, title, background, impact, reporter, occurredAt)。EVT-DIS-005 の緊急度・提出者必須は #2 に合わせて持たない | #2 と整合させる |

- 名前: エンティティ `spi/Issue`、状態 `spi/IssueStatus`、イベント `spi/IssueRegistered`。テーブルは先例 product_visions に倣い複数形 `undecided_ag.issues`
- 長さ制約は Issue の定数（TITLE_MAX_LENGTH=200、REPORTER_MAX_LENGTH=100）を単一の情報源とする（ADR-002）
- background／impact は TEXT（無制限）のため最大長チェックはしない。空文字は null として保存する（任意項目、項目辞書の最小長1）
- reporter は空白のみ・空文字なら null。100文字超は IllegalArgumentException
- @Version は付けない（先例 ProductVision と同じ。更新 UC-DIS-008 で必要になれば追加）
- 参照系（UC-DIS-009）は対象外。コマンドコントローラが登録結果を返すため IssueQueryService#findById のみ用意する
- フロントエンドは対象外

## Tidy First

- 既存コードは変更しない（新規ファイルのみ）ため、事前の整理は不要

## 実装内容

- spi: Issue、IssueStatus、IssueRegistered
- internal: IssueRepository、command/RegisterIssueCommand・RegisterIssueCommandService、query/IssueQueryService、presentation/RegisterIssueRequest・IssueResponse・IssueResponseConverter・IssueCommandController・IssueExceptionHandler（IAE→400、ISE→409、EntityNotFoundException→404、RFC 9457）
- API: POST /api/v1/issues → 200 + IssueResponse
- Flyway: ag/V20261207213100__add_issues_table.sql

## テスト（TDD、AssertJ）

- small: RegisterIssueCommandServiceTest（全項目保存・状態 NEW・任意項目省略・イベント発行・課題名必須・課題名200文字境界・報告者100文字境界）
- medium: IssueMediumTest（保存と参照、イベント発行）、IssueCommandEndpointMediumTest（POST 200・バリデーション 400）

## 検証

- 対象 small／medium、backend small 全体。マイグレーションは Testcontainers の PostgreSQL に適用して確認
