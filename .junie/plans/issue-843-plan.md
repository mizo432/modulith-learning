# Issue #843 UC-DIS-008 課題を更新する 実装計画

## 対象

- UC-DIS-008「課題を更新する」（RDRA: AG-01 プロダクトディスカバリー）
- 更新対象は INF-DIS-03 課題、更新後に EVT-DIS-006「課題が更新された」を発行する

## 前提

- UC-DIS-007 課題登録（#842、PR #1196）は develop にマージ済み。origin/develop を基点にする
- #842 で確定した仕様（エンティティ spi/Issue、状態 spi/IssueStatus、テーブル undecided_ag.issues、属性は項目辞書 2.4 に従う）をそのまま前提にする
- 更新の型は #840（Product Goal の更新）に倣う

## 調査結果（2026-12-08）

- UC-DIS-008: 説明は「既存の課題の詳細・影響・状態を修正する」。前置条件は「ログイン済み」「課題が存在する」。代替フローは必須項目未入力でエラー。制約は「課題名、詳細は必須入力」「詳細は2000文字以内」。後置条件で EVT-DIS-006 を発行
- UC複合図: 条件なし
- ステートマシン図_課題・ステート一覧.tsv・ビジネスルール: 新規 →（UC-DIS-007）→ 調査中 →（UC-DIS-008）→ 解決／保留。解決・保留からの遷移は無い（終端）
- 食い違い:
  - 状態遷移図は 新規→調査中 を UC-DIS-007 起点としているが、#842 で登録時の状態は NEW と確定済み。このため 新規→調査中 を起こす UC が存在しなくなる
  - UC-DIS-008 の制約（詳細必須・2000文字）と EVT-DIS-006 の属性（課題名500／説明2000／影響範囲1000／緊急度／状態 新規・進行中・完了・中止）は、項目辞書 2.4（title 必須200、background／impact 任意 TEXT、状態 NEW／INVESTIGATING／RESOLVED／ON_HOLD）と食い違う。UC-DIS-007 にも同じ食い違いがあり、#842 では項目辞書を優先した

## 判断（コーディネーター承認済み 2026-12-08）

| # | 論点 | 判断 | 根拠（優先した資料） |
|---|------|------|---------------------|
| 1 | 状態遷移 | UC-DIS-008 で許す遷移は NEW→NEW／INVESTIGATING、INVESTIGATING→INVESTIGATING／RESOLVED／ON_HOLD。図に無い遷移（NEW→RESOLVED／ON_HOLD、INVESTIGATING→NEW）は IllegalStateException（409） | ステートマシン図・ビジネスルールの遷移。#842 で登録時が NEW になったため、新規→調査中 は更新 UC が担う |
| 2 | 終端状態 | RESOLVED／ON_HOLD の課題は内容も含め更新不可。IllegalStateException（409） | ステートマシンに終端からの遷移が無い。#840 の先例 |
| 3 | 入力項目と検証 | title 必須・200文字以内、background／impact 任意（TEXT・空白は null）、status 必須。違反は IllegalArgumentException（400）。UC-DIS-008 の「詳細必須・2000文字」と EVT-DIS-006 の桁数・緊急度は採らない | 項目辞書 2.4（#842 と同じ扱い） |
| 4 | 報告者 | 更新対象外（リクエストに持たない、既存値を保持） | UC-DIS-008 の修正対象は詳細・影響・状態のみ |
| 5 | API | PUT /api/v1/issues/{issueId}、200 + 再読込した IssueResponse。不在は EntityNotFoundException（404）、エラーは RFC 9457 | #840 の先例、依頼 |
| 6 | 更新イベント | IssueUpdated(issueId, title, background, impact, reporter, status, occurredAt) | EVT-DIS-006（課題ID・課題名・説明・影響・状態・発生日時）を項目辞書の属性に合わせる。IssueRegistered と同じ形に揃える |
| 7 | 楽観ロック | 入れない（@Version なし）。DB 変更なし | productDiscovery の先例（#837／#840） |

## Tidy First

- RegisterIssueCommandService の private な入力整形・検証（課題名の必須・最大長、blankToNull、最大長チェック）を、パッケージプライベートの IssueInputs に抽出する。更新サービスと共用するため（振る舞いは変えない。refactor コミット）

## 実装内容

- spi: IssueStatus#isTerminal／canTransitionTo、Issue#update(title, background, impact, status, updatedAt)（終端・不正遷移なら ISE）、IssueUpdated
- internal/command: UpdateIssueCommand（@Data @Builder）、UpdateIssueCommandService（入力検証→IAE、対象不在→EntityNotFoundException、Clock・ApplicationEventPublisher）
- internal/presentation: UpdateIssueRequest（@NotBlank／@Size／@NotNull）、IssueCommandController に PUT エンドポイント
- 例外ハンドラは #842 の IssueExceptionHandler（IAE→400、EntityNotFoundException→404、ISE→409）をそのまま使う

## テスト（TDD、AssertJ のみ）

- small: IssueStatusTest（遷移可否の全組合せ）
- small: UpdateIssueCommandServiceTest（全項目更新・報告者と createdAt 不変・updatedAt 更新・イベント発行・許可される遷移・不正遷移 409・終端は更新不可・必須チェック・課題名200文字境界・空白の任意項目は null・対象不在）
- small: IssueCommandControllerTest（PUT 200、入力不備 400、404、409）
- medium: UpdateIssueMediumTest（更新内容の永続化、イベント発行、解決後は更新不可、対象不在）、IssueCommandEndpointMediumTest に PUT のケース

## 検証

- 対象 small／medium、backend small 全体
