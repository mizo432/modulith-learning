# Issue #846 UC-DIS-011 仮説を更新する 実装計画

## 対象

- UC-DIS-011「仮説を更新する」（RDRA: AG-01 プロダクトディスカバリー）
- 更新対象は INF-DIS-05 仮説、更新後に EVT-DIS-008「仮説が更新された」を発行する

## 前提

- UC-DIS-010 仮説作成（#845）は develop に未マージのため、origin/develop を基点に `origin/modulith-learning-845` をマージして取り込む
- #845 で確定した仕様（エンティティ spi/Hypothesis、状態 spi/HypothesisStatus、テーブル undecided_ag.hypotheses、title 必須200／verificationMethod 必須200／hypothesisContent 任意 TEXT、作成時 UNVERIFIED）を前提にする
- 更新の型は #840（Product Goal の更新）と #843（課題の更新）に倣う

## 調査結果（2026-12-08）

- UC-DIS-011: 説明は「仮説の検証方法・結果・学びを修正・更新する」。前置条件は「ログイン済み」「仮説が存在する」。代替フローは必須項目未入力でエラー。制約は「仮説名、検証方法は必須入力」「仮説名は500文字以内」。後置条件で EVT-DIS-008 を発行
- ステートマシン図_仮説・ステート一覧.tsv: 未検証 →（UC-DIS-010）→ 検証中 →（UC-DIS-011）→ 支持／反証。支持・反証からの遷移は無い（終端）
- 条件一覧: 仮説に関するものは「仮説の検証可能性（作成時）」のみで、更新固有の条件は無い
- 食い違い:
  - UC-DIS-011・EVT-DIS-008 は「検証結果」「学び」を更新対象とするが、項目辞書 2.5・物理データモデルの hypothesis に該当列は無い。結果・学びは experiment_plan（項目辞書 2.6、UC-DIS-026 実験結果を記録する）の属性
  - 状態遷移図は 未検証→検証中 を UC-DIS-010 起点とするが、#845 で作成時の状態は UNVERIFIED と確定済み。このため 未検証→検証中 を起こす UC が存在しなくなる
  - EVT-DIS-008 の桁数（仮説名500／仮説内容2000／検証方法1000）と状態名（新規／検証中／検証完了／棄却）は、項目辞書 2.5（title 200、hypothesis_content TEXT、verification_method 200、UNVERIFIED／VERIFYING／SUPPORTED／REFUTED）と食い違う。#845 では項目辞書を優先した

## 判断（コーディネーター承認済み 2026-12-08）

| # | 論点 | 判断 | 根拠（優先した資料） |
|---|------|------|---------------------|
| 1 | 検証結果・学び | 仮説には持たせない。更新対象は title／hypothesisContent／verificationMethod／status。DB 変更なし | 項目辞書 2.5・物理データモデル。結果・学びは experiment_plan（2.6）の属性 |
| 2 | 状態遷移 | UNVERIFIED→UNVERIFIED／VERIFYING、VERIFYING→VERIFYING／SUPPORTED／REFUTED を許可。図に無い遷移（UNVERIFIED→SUPPORTED／REFUTED、VERIFYING→UNVERIFIED）は IllegalStateException（409） | ステートマシン図の遷移。#845 で作成時が UNVERIFIED になったため、未検証→検証中 は更新 UC が担う（#843 と同じ扱い） |
| 3 | 終端状態 | SUPPORTED／REFUTED の仮説は内容も含め更新不可。IllegalStateException（409） | ステートマシンに終端からの遷移が無い。#840／#843 の先例 |
| 4 | 入力検証 | title 必須・200文字以内、verificationMethod 必須・200文字以内、hypothesisContent 任意（TEXT・空白は null）、status 必須。違反は IllegalArgumentException（400）。EVT-DIS-008 の桁数・状態名は採らない | 項目辞書 2.5、UC-DIS-011 制約 1（#845 と同じ扱い） |
| 5 | 関連課題 | issueId は更新対象外（リクエストに持たない、既存値を保持） | UC-DIS-011 の修正対象に関連課題は無い |
| 6 | API | PUT /api/v1/hypotheses/{hypothesisId}、200 + 再読込した HypothesisResponse。不在は EntityNotFoundException（404）、エラーは RFC 9457 | #840／#843 の先例、依頼 |
| 7 | 更新イベント | HypothesisUpdated(hypothesisId, issueId, title, hypothesisContent, verificationMethod, status, occurredAt) | EVT-DIS-008 のペイロードを項目辞書の属性に合わせる。HypothesisCreated と同じ形に揃え status を加える |
| 8 | 楽観ロック | 入れない（@Version なし）。DB 変更なし | productDiscovery の先例（#840／#843） |

## Tidy First

- CreateHypothesisCommandService の入力検証・整形（仮説名の必須・最大長、検証方法の必須・最大長）を、パッケージプライベートの HypothesisInputs に抽出する。更新サービスと共用するため（振る舞いは変えない。refactor コミット）

## 実装内容

- spi: HypothesisStatus#isTerminal／canTransitionTo、Hypothesis#update(title, hypothesisContent, verificationMethod, status, updatedAt)（終端・不正遷移なら ISE）、HypothesisUpdated
- internal/command: UpdateHypothesisCommand（@Data @Builder）、UpdateHypothesisCommandService（入力検証→IAE、対象不在→EntityNotFoundException、Clock・ApplicationEventPublisher）
- internal/presentation: UpdateHypothesisRequest（@NotBlank／@Size／@NotNull）、HypothesisCommandController に PUT エンドポイント、HypothesisExceptionHandler に ISE→409 を追加

## テスト（TDD、AssertJ のみ）

- small: HypothesisStatusTest（遷移可否の全組合せ、終端判定）
- small: UpdateHypothesisCommandServiceTest（全項目更新・issueId と createdAt 不変・updatedAt 更新・イベント発行・許可される遷移・不正遷移・終端は更新不可・必須チェック・200文字境界・空白の仮説内容は null・対象不在）
- medium: HypothesisCommandEndpointMediumTest に PUT のケース（200 で永続化、入力不備 400、不在 404、終端からの更新 409、いずれも RFC 9457）

## 検証

- 対象 small／medium、backend small 全体（`:backend:test`）
