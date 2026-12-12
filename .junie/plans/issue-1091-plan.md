# Issue #1091 UC-SR-010 フィードバックからバックログ候補を作成する 実装計画

## 対象

- UC-SR-010「フィードバックからバックログ候補を作成する」（RDRA: AG-06 成果適応の UC-SR 系、BUC-LR-01、アクター ACT-02 PO）
- 対応方針が ADD_BACKLOG のReviewフィードバックから、Story・Feature・Epic のいずれかのバックログ候補（タイトル・説明・優先順位）を作成し、元のフィードバックとの関連（ID）を保持する
- 後置条件: バックログ候補（INF-SR-07）を元のフィードバックに紐付けて保存し、EVT-SR-010 を発行する

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-SR-010 フィードバックからバックログ候補を作成する.md`
- AG-06 は SR 系（成果適応）の定義に従う（UC-MF 系ではない）
- #1088（フィードバック記録）、#1089（分類）、#1090（対応方針の決定）の `ReviewFeedback`・`ReviewFeedbackDisposition` を土台にする
- 着手時に指示された「既存の計画ドキュメント」は、この作業ツリーにはなかった。WIP コミット `852b89340`（Windows の takt で作成）に入っていたのはテスト 7 ファイルだけで、テストのコメントは計画の R1・R4・R5・R6 と設計判断 D6・D7 を参照している。この計画は、テスト・spec・RDRA 資料から作り直したもので、テストの内容から意味が分かる番号（R1・R4・R5・R6・D6・D7）は同じ意味で定義した。元の計画と番号の意味が食い違う可能性がある
- spec は計画の置き場を「docs 配下（既存の計画置き場）」としているが、既存の計画（#1064〜#1088）は `.junie/plans/` にあるため、ここに置く

## Tidy First（振る舞いを変えない整理、1回）

1. `DecideReviewFeedbackDispositionCommandService` の private メソッド `requireFeedbackOf`（フィードバックの存在と対象 Sprint Review への所属を確かめ、別の Review のフィードバックは存在を明かさず 404 にする）を、`SprintReviewCommandSupport.requireFeedbackOf(ReviewFeedbackRepository, SprintReview, SnowflakeId)` に移した。メッセージと filter の条件は変えていない。UC-SR-010 も同じ 404 の契約を使うため

整理の後、テストを追加する前のコミット（`f37e6678c`）に整理だけを入れた作業ツリーで、outcomeAdaptation の small テスト（25 クラス・584 件）を変更なしで実行し、すべて成功した。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | 保存先 | 新しいテーブル `undecided_ag.sprint_review_backlog_candidates`。FK は同じスキーマの `sprint_review_feedbacks(id)` だけに張る。requirementBacklog の `backlog_items` には書き込まない | spec の実装方針、AGENTS.md（モジュール跨ぎは ID 参照とイベント連携のみ）。物理データモデルに sprint_review 系の表はない |
| R2 | バックログへの実際の登録 | 行わない。EVT-SR-010 の発行だけにする | UC-SR-010 の後置条件にバックログへの登録はない。UC-SR-009 制約1「自動登録禁止」 |
| R3 | 種類 | STORY / FEATURE / EPIC のコード値。VARCHAR(20) で CHECK 制約を付ける | INF-SR-07 #3、項目辞書の区分値、ADR-003 |
| R4 | タイトルの長さ | 必須・200 文字（`BacklogCandidate.TITLE_MAX_LENGTH`） | 項目辞書の名称 VARCHAR(200)。EVT-SR-010 の 255 文字は正本にしない |
| R5 | 説明の長さ | 任意・TEXT で上限なし | 項目辞書の説明 TEXT 無制限。EVT-SR-010 の 1000 文字は正本にしない |
| R6 | 多重度 | 1 つのフィードバックから複数の候補を作れる。feedback_id に一意制約を張らない | INF-SR-07 の関連情報「INF-SR-05 と多対1」 |
| R7 | 優先順位 | 必須の整数で 1 以上（D7） | UC-SR-010 基本フロー7・制約2 を、INF-SR-07・EVT-SR-010 の「任意」より優先した |
| R8 | 更新日時（INF-SR-07 #8） | 持たない | UC-SR-010 に候補を更新する操作がない |
| R9 | イベントの属性 | 候補ID、フィードバックID、Sprint Review ID、Sprint ID、種類、タイトル、説明、優先順位、作成日時 | EVT-SR-010 の属性に、既存の EVT-SR-009 と同じく Review と Sprint の ID、および種類を加えた |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `POST /api/v1/sprints/{sprintId}/sprint-review/feedbacks/{feedbackId}/backlog-candidates`。200 と `BacklogCandidateResponse`（ID は文字列） | 既存のコマンド API は 200 を返している。既存の `SprintReviewCommandController` に置き、`SprintReviewExceptionHandler` の Problem Details（RFC 9457）を適用する |
| 集約 | `BacklogCandidate` をReviewフィードバックとは別の集約にし、`feedback_id` で参照する | INF-SR-07 は独自の ID を持つリソース。対応方針（INF-SR-06）と同じ形 |
| 権限 | 対象チームの PO だけ（`ScrumTeamRoleCheck.isProductOwner`）。それ以外は 403 | UC-SR-010 制約3 |
| 対応方針の確認 | 対応方針が ADD_BACKLOG のときだけ作成できる。未決定・他の方針は 409（`IllegalStateException`）。判定は enum 定数で行う | UC-SR-010 前置条件2、spec「状態不整合は 409」、ADR-003 |
| 対応方針の扱い | 読むだけで変更しない | 対応方針の所有者は UC-SR-009 |
| D6 判定順 | Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ フィードバックの存在と所属（404）→ 対応方針（409）→ 入力の検証（400） | 既存の UC-SR-009 と同じ順。権限のない操作者にフィードバックの有無を明かさない |
| D7 優先順位の下限 | 1（`BacklogCandidate.PRIORITY_MIN`） | `sprintExecution/spi/Task.java` の `PRIORITY_MIN = 1` の前例に合わせた |
| 入力の検証 | Request の Bean Validation に加え、`BacklogCandidate.create` でも必須・上限・下限を検証する | サービスを直接呼んだ場合も不変条件を守る |
| 日時 | `Clock` の現在時刻を `created_at` に記録する | spec「日時は java.time + Clock」 |

## 実装内容

- outcomeAdaptation.spi: `BacklogCandidate`、`BacklogCandidateType`、`BacklogCandidateCreated`（新規）
- outcomeAdaptation.internal: `BacklogCandidateRepository`、`CreateBacklogCandidateCommand`、`CreateBacklogCandidateRequest`、`CreateBacklogCandidateCommandService`、`BacklogCandidateResponse`（新規）、`SprintReviewQueryService#findBacklogCandidateById`（追加）、`SprintReviewCommandController#createBacklogCandidate`（追加）、`SprintReviewCommandSupport#requireFeedbackOf`（Tidy First で移動）
- Flyway: `db/migration/ag/V20261212130000__add_sprint_review_backlog_candidates_table.sql`（既存の最新 `V20261212120000` と重複しない）

## 未対応・確認事項

- SR-04 フィードバック評価画面（frontend）からの入口は実装していない。`frontend/src` には Sprint Review のフィードバック系 API（`sprint-review/feedbacks`）を呼ぶ箇所がまだない
- 作成した候補を requirementBacklog のバックログへ登録する処理（EVT-SR-010 の購読）は実装していない（R2）

## テスト（アサーションは AssertJ）

- small: `BacklogCandidateTest`、`BacklogCandidateTypeTest`、`BacklogCandidateMigrationTest`、`CreateBacklogCandidateCommandServiceTest`（判定順・403・404・409・400、保存の後のイベント発行、対応方針を変更しないこと）、`SprintReviewCommandControllerTest`（応答の形、400・403・404・409）、`SprintReviewQueryServiceTest`（コンストラクタの配線）
- medium: `CreateBacklogCandidateMediumTest`（実際の ScrumTeam・Sprint、対応方針は決定 API を通して決める、テーブルへの保存、EVT-SR-010 の受信、`backlog_items` に書き込まないこと、403・404・409・400）
