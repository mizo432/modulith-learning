# Issue #1095 UC-SR-014 Sprint Review結果を確認する 実装計画

## 対象

- UC-SR-014「Sprint Review結果を確認する」（RDRA: AG-06 成果適応の UC-SR 系）
- 完了（COMPLETED）した Sprint Review の結果（Sprint Goal と達成状況、計画と実績、完了・未完了 Story、デモ対象と成果、参加者、フィードバックと対応方針、バックログ候補、決定事項と継続確認事項、既存 Story の変更記録）を参照する
- 参照のみで、状態の変更・イベントの発行はしない（UC-SR-014 関連イベント「-」）

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-014 Sprint Review結果を確認する.md`（前置条件「Sprint Reviewが完了していること」、基本フロー3〜12、代替フロー2a・8a）
- 補助資料: UC複合図（参照する情報は INF-SR-01・05・06・07・08）
- `2_RDRASpec/項目辞書.md` と `2_RDRASpec/物理データモデル.md` には Sprint Review の定義がない（`.junie/plans/issue-1094-plan.md` と同じ前提）。新しい項目・列は作らない
- 終了（#1094 UC-SR-013）で Sprint Review は COMPLETED まで遷移する

## Tidy First（振る舞いを変えない整理）

1. `SprintReviewQueryService#findOutcomeBySprintId` のラムダから、成果の組み立て（準備内容の読み込み、Sprint Goal と Sprint Backlog の照会）を private メソッド `toOutcome(SprintReview)` に抜き出した。Sprint の ID は引数ではなく `review.getSprintId()` から取る（同じ Sprint の Review を照会した結果なので値は同じ）
2. `findDecisionById` の継続確認事項の読み込みを private メソッド `loadDecisionCollections(ReviewDecision)` に抜き出した（既存の `loadFeedbackCollections` と同じ形）
3. `SprintReviewQueryService` の import の順序（`ExistingStoryChange` と `BacklogCandidate`）を揃え、`SprintReviewQueryController` のクラス Javadoc に UC-SR-014 を追記した（コメントと import のみ）

整理 1・2 は、それぞれの後に既存の `SprintReviewQueryServiceTest`（12件）と `SprintReviewQueryControllerTest`（25件）を変更せずに実行し、すべて成功した。整理 3 はクラスファイルが変わらず、Gradle がテストを最新と判定した。

実施の順序: ワークフローのテスト作成工程では本番コードを編集できないため、テスト作成（Red の確認）を先に行い、Tidy First は実装工程の冒頭で行った。Tidy First の確認では、追加したテストを一時的に外し、整理前の既存テストだけで振る舞いが変わらないことを確かめた。

## RDRA 資料・spec と現行コードの食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）と、現行コードの事実で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | デモ結果の取得元（spec「#1087（UC-SR-007）の記録（DemoResult 相当のリポジトリ）」） | `SprintReview` のデモ対象（`sprint_review_demo_targets` の demo_outcome・demo_result・failure_reason・demonstrated_at）から取り、既存の `SprintReviewResponse.DemoTargetResponse` で返す | #1087 は UC-SR-006（`.junie/plans/issue-1087-plan.md`）で、デモの結果はデモ対象の列に保存されている。DemoResult というリポジトリはない |
| R2 | コントローラのテストのサイズ（spec「既存の SprintReviewQueryControllerTest の流儀（@Tag("medium")、TestcontainersConfiguration）」） | 既存の small の `SprintReviewQueryControllerTest`（standalone の MockMvc）にケースを追加し、加えて `@Tag("medium")` と `TestcontainersConfiguration` を使う `ConfirmSprintReviewResultMediumTest` を新規に作った | 既存の `SprintReviewQueryControllerTest` は `@Tag("small")`。medium の流儀は `EndSprintReviewMediumTest` にある。spec の両方の意図（既存の流儀、medium での確認）を満たす |
| R3 | 計画ドキュメントの置き場所（spec「docs/plans/ 配下」） | `docs/plans/issue-1095-plan.md` に作り、命名と形式は既存の `.junie/plans/issue-NNNN-plan.md` に合わせた | `docs/plans` は存在せず、既存の計画は `.junie/plans/` にある。spec の明示を優先した |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| 前置条件のガード | `SprintReview#requireResultConfirmable()` は COMPLETED 以外（NOT_PREPARED・PREPARING・PREPARED・IN_PROGRESS）で `IllegalStateException`（409）。判定は enum 定数で行う | UC-SR-014 前置条件、ADR-003。成果確認の `requireOutcomeConfirmable`（PREPARED 以降を許す）とは別のガードにした |
| 照会の順序 | ガードを先に検証し、成果や各記録はその後に取得する | 完了前の Review について余計な照会をしない（既存の成果確認と同じ） |
| 結果の構成 | `SprintReviewResultResponse(sprintReview, outcome, feedbacks, backlogCandidates, decisions, storyChanges)`。各項目は既存の `SprintReviewResponse`・`SprintOutcomeResponse`・`ReviewFeedbackResponse`・`ReviewFeedbackDispositionResponse`・`BacklogCandidateResponse`・`ReviewDecisionResponse`・`ExistingStoryChangeResponse` の `from` をそのまま使う | spec「既存 Response の from を組み合わせ、重複した変換を作らない」 |
| 対応方針の引き方 | `feedbacks` の各要素を `{feedback, disposition}` の組にする。未決定なら disposition は null | 「フィードバックごとに対応方針を引ける形」。対応方針はフィードバックごとに 1 件（INF-SR-06 単一性） |
| 記録の範囲 | 対応方針・バックログ候補・変更記録は、この Review のフィードバック ID で取得する。決定事項は Sprint Review の ID で取得する | 候補と変更記録は feedbackId しか持たない。他の Review の記録を混ぜない |
| 並び順 | フィードバックは記録日時・ID、決定事項は記録日時・ID、バックログ候補は作成日時・ID、変更記録は変更日時・ID の昇順 | フィードバックは UC 基本フロー8「記録日時の順」。他は spec に定めがないため、既存のフィードバック一覧と同じ形で順序を決定的にした |
| 複数の結果（代替フロー2a） | `GET /api/v1/sprint-reviews/results?sprintIds=..&sprintIds=..`。指定した順に単一の照会を繰り返し、最初に失敗した Sprint の例外（未開始なら 404、完了前なら 409）で全体を失敗にする。一部の結果だけを返すことはしない | spec は 404 と 409 が同時に起きたときの優先順位を定めていない。既存の `findFeedbacksByIds` と同じく指定順に評価する形が単純で、結果も決定的になる。404 を常に優先するなどの、要求にない優先順位は作らない |
| ID の受け取り | 既存と同じく文字列で受け、`RequestIds.of` で変換する。数値でなければ 400 | 既存の参照 API と同じ |
| 遅延読み込み | 準備内容・議題（`loadCollections`）、フィードバックの関連・添付資料（`loadFeedbackCollections`）、決定事項の継続確認事項（`loadDecisionCollections`）をトランザクションの中で初期化してから返す | 応答への変換はトランザクションの外で行うため（既存の流儀） |
| 代替フロー8a | 追加実装なし。単一の結果にフィードバック一覧が含まれ、過去の Review は sprintId を変えて参照できる | spec 実装内容4 |

## 実装内容

- outcomeAdaptation.spi: `SprintReview#requireResultConfirmable`（追加）
- outcomeAdaptation.internal:
  - `SprintReviewQueryService#findResultBySprintId`・`#findResultsBySprintIds`（追加）
  - `SprintReviewResult`（新規、照会結果）、`SprintReviewResultResponse`（新規、`FeedbackResultResponse` を含む）
  - `SprintReviewQueryController#getSprintReviewResult`（`GET /api/v1/sprints/{sprintId}/sprint-review/result`）・`#getSprintReviewResults`（`GET /api/v1/sprint-reviews/results`）（追加）
  - リポジトリの派生クエリ: `ReviewDecisionRepository#findBySprintReviewIdOrderByRecordedAtAscIdAsc`、`BacklogCandidateRepository#findByFeedbackIdInOrderByCreatedAtAscIdAsc`、`ExistingStoryChangeRepository#findByFeedbackIdInOrderByChangedAtAscIdAsc`
- 例外ハンドラ: 変更なし（`SprintReviewExceptionHandler` は `SprintReviewQueryController` を対象にし、`EntityNotFoundException` を 404、`IllegalStateException` を 409、`IllegalArgumentException` を 400 の Problem Details に変換している）
- Flyway: なし（読み取りのみ）

## 未対応・確認事項

- SR-05 画面（frontend）は実装していない
- UC 制約3「共有」のための専用機能は実装していない（API の URL で参照できる）
- `sprintIds` の重複の排除や件数の上限は設けていない（spec に指定がない）
- 準備完了から開催中への遷移 API がないため、テストでは状態を DB またはリフレクションで直接設定している（`.junie/plans/issue-1094-plan.md` の R3 と同じ）
- 遅延読み込みの初期化は、medium テストが `@Transactional` のため LazyInitializationException として観測できない。初期化の呼び出しはコードで確認した

## テスト（アサーションは AssertJ）

- small:
  - `SprintReviewResultTest`（完了なら通る、COMPLETED 以外の4状態で拒否）
  - `SprintReviewQueryServiceTest`（未開始は空で他を照会しない、完了前は拒否して他を照会しない、成果、フィードバックの順序と対応方針の対応、この Review の候補と変更記録だけ、決定事項と継続確認事項、複数の結果の順序・404・409）
  - `SprintReviewQueryControllerTest`（単一の結果の JSON、404・409・400、複数の結果の JSON と順序、404・409・400）
- medium: `ConfirmSprintReviewResultMediumTest`（実際の Sprint・Sprint Goal・Sprint Backlog と保存した各記録で、DB から読み直した結果、記録日時の順、別の Sprint の記録が混ざらないこと、記録がなくても空の一覧、409・404、照会で状態と version が変わらないこと、複数の結果の順序・409・404）
