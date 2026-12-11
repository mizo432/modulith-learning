# Issue #1075 UC-SP-018 ソース管理情報を関連付ける 実装計画

## 対象

- UC-SP-018「ソース管理情報を関連付ける」（RDRA: AG-04 スプリント実行、BUC-SP-02、ACT-04、優先度 高）
- 対象モジュール: `undecided.agiloom.sprintExecution`
- 開発チームが Sprint Backlog項目（INF-SP-03）に、ES-03（ソース管理システム）から取得したコミット・ブランチ・PR を関連付け、EVT-SP-014 を発行する
- UC の要点
  - 前置条件: ログイン済み、INF-SP-03 が存在、ES-03 と連携済み
  - 基本フロー4: コミット・ブランチ・PR を選択する。基本フロー6: システムが ES-03 から情報を取得し、Sprint Backlog項目と関連付ける
  - 代替フロー4a: ES-03 に接続できない場合はエラーメッセージを表示し、利用者が再試行する
  - 後置条件: 関連付けが成立し、EVT-SP-014 が発行される
  - 制約: ES-03 との連携、ES-03 への接続権限

## 調査結果

- 項目辞書・物理データモデル（`2_RDRASpec/`）、詳細設計のテーブル定義には AG-04 のソース管理情報の定義が無い
- EVT-SP-014 属性一覧: commit_hash（64）、branch_name（255）、pull_request_url（1000）、linked_by。処理フローは「保存」「アクティビティ記録（INF-SP-07）」、トリガーは「Gitフック受信」、コミットハッシュは40桁16進
- SCR-015 の「ソース管理情報」は String 500 文字以内
- 要求バックログ版の UC-BL-025（#828／#1131）が `requirementBacklog` に実装済み。GitHub クライアント（`GitHubSourceControlClient`）、スクラムチーム単位のリポジトリ設定（`SourceControlRepositorySetting`）、種別の区分値（`SourceControlLinkType`）、長さの定数（`BacklogItemSourceControlLink`）がある

## RDRA 成果物間の食い違いと解決

優先順位（spec）: 項目辞書 ＞ 物理データモデル ＞ UC本文 ＞ EVT属性一覧・画面仕様

| 論点 | 資料ごとの記述 | 採用 | 根拠 |
|------|---------------|------|------|
| 保持する項目 | EVT: commit_hash／branch_name／pull_request_url。SCR-015: ソース管理情報 500 文字。項目辞書・物理データモデル: 定義なし | link_type（区分値）＋ identifier ＋ title ＋ url ＋ linked_by | 優先度1・2の資料に定義がない。EVT・画面は項目の正本にしない。UC 手順4の選択肢を区分値で表し、ES-03 の候補の形に合わせる |
| 最大長 | EVT: 64／255／1000。画面: 500 | identifier 255、title 200、url 2000 | ES-03 クライアントの出力上限である `BacklogItemSourceControlLink` の定数を参照する（ADR-002） |
| 必須性 | UC: 種別の選択は必須 | linkType・identifier は必須、title・url は任意 | UC（優先度3）。ブランチには URL が無い |
| コミットハッシュの形式 | EVT: 40桁16進 | 検証しない | 識別子は ES-03 から取得した候補に一致するものに限る。EVT は正本にしない |
| 発生のきっかけ | EVT: Gitフック受信。UC: 利用者の操作 | 利用者の操作（REST API） | UC本文が EVT より優先 |
| アクティビティの記録 | EVT 処理フロー2。UC本文には記載なし | 記録する（`ActivityType.SOURCE_CONTROL_LINKED` を追加）し、EVT-SP-016 を発行する | UC と矛盾しない。同じモジュールの前例（UC-SP-012 依存関係定義）にならう |

## コマンド／クエリの判断

| 操作 | 種別 | 理由 |
|------|------|------|
| 関連付け（POST `/api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/source-control-links`） | コマンド | 関連付けとアクティビティを保存し、イベントを発行する（状態変更あり） |
| 候補取得（GET `.../source-control-candidates?linkType=`） | クエリ | ES-03 から読み取るだけで、状態を変更しない |
| 関連付け結果の再読込（`SprintSourceControlLinkQueryService#findById`） | クエリ | 読み取りのみ |

ArchitectureTest の CQRS 規則に従い、コントローラもコマンド用とクエリ用に分ける。

## 設計判断

| # | 判断 | 根拠 |
|---|------|------|
| 1 | ES-03 の候補取得は requirementBacklog の spi にポート `SourceControlCandidateQuery#fetchCandidates(backlogItemId, linkType)` を置き、実装を requirementBacklog の internal に置く。sprintExecution からは `SprintBacklogItem.backlogItemId` を渡す | リポジトリ設定（スクラムチーム単位）と GitHub クライアントの正本が requirementBacklog にあり、二重に持たない。sprintExecution → requirementBacklog.spi の依存は既存（`SprintPointsQuery`）と同じ向き |
| 2 | 関連付け時はサーバ側で ES-03 の候補を取得し直し、識別子が一致した候補の title・url を保存する。一致しなければ 400 | 基本フロー6「システムが ES-03 から情報を取得し関連付ける」 |
| 3 | 入力・存在・重複の検査は ES-03 への問い合わせより前に行う。ES-03 で失敗したら何も保存・発行しない | 代替フロー4a。不要な外部呼び出しを避ける |
| 4 | ES-03 の接続・応答失敗（GitHub の 401／403 を含む）は 502 とし、固定の文言で再試行を促す。例外の内容は返さない | 代替フロー4a、制約2「ES-03への接続権限」を接続資格（リポジトリ設定のトークン）と解釈 |
| 5 | リポジトリ設定が無い（ES-03 と未連携）場合は 409 | 前置条件「ES-03と連携していること」 |
| 6 | 対象のスプリント・Sprint Backlog項目が無い（論理削除済み・別スプリント所属を含む）場合は 404 | 前置条件「INF-SP-03 が既に存在すること」 |
| 7 | 同じ項目・種別・識別子の関連付けは 409。DB にも UNIQUE 制約を置き、一意制約違反も 409 | 後置条件の「関連付けられる」は状態であり、重複行は同じ関連付けを二重に表す |
| 8 | 利用者の権限（チームメンバーかどうか）は判定しない | sprintExecution の前例（#1070、#1072）と AGENTS.md の方針で、認可は API Gateway に寄せている |
| 9 | 種別の区分値は `requirementBacklog.spi.SourceControlLinkType` を使う | ポートの引数に必要で、値も同じ |
| 10 | 楽観ロック用の version 列を持つ | AGENTS.md の排他制御の規約 |

## モジュール外（requirementBacklog）を変更する理由

- ES-03 との連携に必要なリポジトリ設定と GitHub クライアントの正本が requirementBacklog にあるため、ポート（spi）と実装（internal）を requirementBacklog に追加した
- ポートの戻り値と例外として使うため、`SourceControlCandidate` と `SourceControlExternalException` を internal から spi へ移した（Tidy 2・3）。UC-BL-025 の振る舞いは変えていない

## Tidy First（振る舞いを変えない整理）

1. sprintExecution の presentation に `RequestIds.of(String)` を追加し、5つのコントローラ（Dependency／Impediment コマンド・クエリ／Notification／SprintBoard）の `private static idOf` を置き換えた。前例は `outcomeAdaptation/internal/RequestIds`
2. `requirementBacklog/internal/SourceControlCandidate` を spi へ移し、public record にした（利用側とテストの import を更新）
3. `requirementBacklog/internal/SourceControlExternalException` を spi へ移し、public にした（利用側とテストの import を更新）

## 実装内容

- requirementBacklog
  - spi: `SourceControlCandidateQuery`、`SourceControlCandidate`（移動）、`SourceControlExternalException`（移動）
  - internal: `SourceControlCandidateQueryImpl`（項目 → チームのリポジトリ設定 → GitHub。項目・設定が無ければ IllegalStateException）
- sprintExecution
  - spi: `SprintBacklogItemSourceControlLink`（エンティティ）、`SprintBacklogItemSourceControlLinked`（EVT-SP-014）、`ActivityType.SOURCE_CONTROL_LINKED`
  - internal: `SprintBacklogItemSourceControlLinkRepository`
  - internal/command: `LinkSprintSourceControlInfoCommand`、`LinkSprintSourceControlInfoCommandService`
  - internal/query: `SprintSourceControlCandidateQueryService`、`SprintSourceControlLinkQueryService`
  - internal/presentation: `SprintSourceControlLinkCommandController`、`SprintSourceControlCandidateQueryController`、`LinkSprintSourceControlInfoRequest`、`SprintSourceControlLinkResponse`、`SprintSourceControlCandidatesResponse`、`SprintSourceControlExceptionHandler`（RFC 9457）、`RequestIds`
- Flyway: `V20261211100000__add_sprint_backlog_item_source_control_links_table.sql`

## テスト（TDD、AssertJ）

- small
  - `LinkSprintSourceControlInfoCommandServiceTest`: ES-03 の候補の値で保存、3種別、問い合わせに渡す ID、アクティビティ、イベントの順序と内容、入力検証（必須・空白・最大長の境界）、存在しない項目、重複、ES-03 に無い識別子、ES-03 の失敗時に何も作らないこと、未連携
  - `SprintSourceControlCandidateQueryServiceTest`、`SourceControlCandidateQueryImplTest`
  - `SprintSourceControlLinkCommandControllerTest`、`SprintSourceControlCandidateQueryControllerTest`（200／400／404／409／502、502 で例外の内容を返さないこと）
- medium
  - `LinkSprintSourceControlInfoMediumTest`: DB 保存（version 0）、アクティビティ、イベント、重複、種別違いは別の関連付け、UNIQUE 制約、ES-03 の失敗時に保存しないこと（ES-03 はスタブに差し替え）

## 残課題

- SCR-015（Sprint Board）のフロントエンドは対象外（#1070、#1072 と同じ扱い）
- 権限判定: UC-BL-025 の候補取得はチームメンバー判定をしているが、本 UC はモジュールの方針に合わせて判定しない。UC-SP-018 でもメンバー判定が必要と判断された場合は、ポートに actorEmployeeId を追加し、拒否時に 403 を返す設計に変える
- Git フック（Webhook）による自動の関連付け、関連付けの一覧表示・解除は UC-SP-018 の範囲外
