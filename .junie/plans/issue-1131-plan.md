# Issue #1131 計画：UC-BL-025 ソース管理情報をES-03から自動取得して関連付ける

## 前提（2026-12-02 ユーザー決定：案A）

- リポジトリ設定はスクラムチーム単位で保持する（バックログ項目がチーム単位のため）
- GitHub トークンは既存の `EncryptedStringConverter`（Jasypt）で暗号化して DB に保存する。API の応答にトークンは含めず、設定済みかどうかだけを返す
- 取得は GitHub REST API を RestClient で呼ぶ（bankReg の BankcodeJp クライアントが先例。ログ用インターセプタ付き、接続5秒・読み取り15秒のタイムアウトを設定する）
- ES-03 接続エラー時は 502 で返し、画面にエラーメッセージと再試行手段を表示する（UC-BL-025 代替フロー 4a）。サーバー側のリトライは行わず、利用者の再試行に委ねる
- 関連付けの保存は #828 の既存API（手動登録）を再利用する
- 権限は設定の保存・参照、候補の取得いずれもチームメンバー（`ScrumTeamSubset.isTeamMember`）。それ以外は 403

## Tidy First

新規ファイルが中心。既存ファイルの変更は `SourceControlLinkExceptionHandler`（対象コントローラと502マッピングの追加）、`SourceControlLinkSection`（取得UIと設定ダイアログの追加）、`BacklogItemDetail`（scrumTeamId プロパティの受け渡し）のみで、いずれも #828 の規約を踏襲し、追加に必要な最小限の整理に留める。

## Backend 設計

### リポジトリ設定
- spi `SourceControlRepositorySetting`（テーブル `undecided_ag.source_control_repository_settings`、scrum_team_id に UNIQUE）
  - id、scrumTeamId、owner（VARCHAR 100、必須）、repository（VARCHAR 100、必須）、accessToken（TEXT、`@Convert(EncryptedStringConverter)`、任意）、createdAt、updatedAt、`@Version version_col`
  - 定数：OWNER_MAX_LENGTH=100、REPOSITORY_MAX_LENGTH=100、TOKEN_MAX_LENGTH=512（平文の長さで検証）
- internal `SourceControlRepositorySettingRepository`（findByScrumTeamId）
- `SaveSourceControlRepositorySettingCommand`／`SaveSourceControlRepositorySettingCommandService`
  - 検証順：チーム不存在→400、メンバーでない→403、owner 空白・100超→400、repository 空白・100超→400、トークン512超→400
  - 新規作成と更新（upsert）。更新時にトークンが null の場合は既存トークンを保持する
- `SourceControlRepositorySettingQueryService`：設定を返す。未設定の場合は空として扱い、応答側で未設定を表す
- `SourceControlRepositorySettingResponse`：scrumTeamId、owner、repository、tokenConfigured（トークン自体は含めない）
- API（いずれも ResponseEntity で包む。アーキテクチャテスト対策）
  - PUT `/api/v1/scrum-teams/{scrumTeamId}/source-control-repository-setting` → 200
  - GET 同パス（`actorEmployeeId` パラメータ）→ 200。未設定時は owner/repository が null、tokenConfigured=false

### 候補取得（GitHub API）
- `GitHubApiConfig`：`gitHubRestClient` Bean（ベースURLは `agiloom.source-control.github-api-base-url`、既定 `https://api.github.com`。LoggingClientHttpRequestInterceptor とタイムアウトを設定）と `GitHubSourceControlClient` Bean
- `GitHubSourceControlClient`：owner/repository/トークンを受けて種別ごとの一覧を返す。トークンがあれば `Authorization: Bearer` を付ける
  - コミット：GET `/repos/{owner}/{repo}/commits?per_page=30` → 識別子=SHA、タイトル=コミットメッセージの先頭行、URL=html_url
  - ブランチ：GET `/repos/{owner}/{repo}/branches?per_page=100` → 識別子=タイトル=ブランチ名、URL=null
  - PR：GET `/repos/{owner}/{repo}/pulls?state=all&per_page=30&sort=updated&direction=desc` → 識別子=PR番号、タイトル=PRタイトル、URL=html_url
  - HTTPエラー・通信エラーは `SourceControlExternalException` に包む
- `SourceControlCandidate`（record：linkType、identifier、title、url）
- `FetchSourceControlCandidatesQueryService`：項目不存在→400、チーム不存在→400、メンバーでない→403、設定なし→400、クライアントの例外はそのまま伝播
- API：GET `/api/v1/backlog-items/{backlogItemId}/source-control-candidates?linkType=&actorEmployeeId=` → 200 `{candidates: [...]}`
- `SourceControlLinkExceptionHandler` に新コントローラ3つを追加し、`SourceControlExternalException` → 502 のマッピングを追加する
- Flyway `V20261202160000__add_source_control_repository_settings_table.sql`

## Frontend 設計

- `sourceControlSettingService.ts`（新規）：getSetting／saveSetting
- `sourceControlLinkService.ts` に `fetchCandidates` と `SourceControlCandidate` 型を追加
- `SourceControlLinkSection`：props に `scrumTeamId` を追加（`BacklogItemDetail` から受け渡し）
  - 「リポジトリ設定」ボタンとダイアログ（owner、repository、トークン。トークン欄は設定済みの場合に変更時のみ入力する旨を表示し、空欄で保存すると保持される）
  - 「ES-03から取得」ブロック：種別セレクトと取得ボタン。成功時は候補一覧（識別子・タイトルと「関連付ける」ボタン）を表示し、押すと既存の関連付けAPIで保存する。失敗時はエラーメッセージと「再試行」ボタンを表示する。設定が未登録の場合はその旨の注記を表示する
  - いずれも編集可能な場合（canEdit）のみ表示する

## テストリスト

### Backend small
- 設定を初めて保存したとき、設定が作成され owner と repository が返る
- 設定を更新したとき、owner と repository が新しい値になる
- 更新時にトークンを省略したとき、既存のトークンが保持される
- 更新時にトークンを指定したとき、トークンが差し替わる
- チームが存在しないとき、設定の保存は例外となる
- チームメンバーでないとき、設定の保存は権限例外となる
- owner が空白のとき、設定の保存は例外となる
- owner が100文字を超えるとき、設定の保存は例外となる
- repository が空白のとき、設定の保存は例外となる
- トークンが512文字を超えるとき、設定の保存は例外となる
- 設定を取得したとき、トークン自体は含まれず設定済みフラグだけが返る
- 設定が無いチームの設定を取得したとき、未設定として返る
- チームメンバーでないとき、設定の取得は権限例外となる
- 候補取得でコミットを選んだとき、GitHub のコミット一覧が候補として返る
- 候補取得でブランチを選んだとき、GitHub のブランチ一覧が候補として返る
- 候補取得でプルリクエストを選んだとき、GitHub のPR一覧が候補として返る
- リポジトリ設定が無いとき、候補取得は例外となる
- チームメンバーでないとき、候補取得は権限例外となる
- GitHub API がエラーを返したとき、候補取得は外部システム例外となる
- GitHub クライアントがコミット応答を変換したとき、識別子はSHA、タイトルはメッセージの先頭行、URLは html_url になる
- GitHub クライアントがブランチ応答を変換したとき、識別子とタイトルはブランチ名になる
- GitHub クライアントがプルリクエスト応答を変換したとき、識別子はPR番号、タイトルはPRタイトルになる
- トークンがあるとき、GitHub クライアントは Authorization ヘッダを送る
- GitHub API が401を返したとき、GitHub クライアントは外部システム例外を投げる

### Backend medium
- 設定を保存したとき、DB のトークン列は平文と異なる値で保存され、読み戻すと元のトークンに戻る
- 候補取得（スタブの GitHub クライアント）を行ったとき、候補が返る

### Frontend
- ES-03から取得を押したとき、候補一覧が表示される
- 候補の関連付けるを押したとき、候補の識別子・タイトル・URLで関連付けAPIが呼ばれる
- 取得に失敗したとき、エラーメッセージと再試行ボタンが表示され、再試行すると候補が表示される
- リポジトリ設定ダイアログで保存したとき、設定APIが呼ばれる
- リポジトリ設定が未登録のとき、未登録の注記が表示される

## 見込み

約4.5時間（backend 約2時間、frontend 約1.5時間、検証 約1時間）
