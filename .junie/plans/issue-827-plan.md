# Issue #827 UC-BL-023 Story Mappingを行う（第1段：マップ基盤）実装計画

## 対象

- UC: docs/22 要件定義書/AG アジルーム/03 機能要件/AG-02 要求バックログ管理/03.システム境界/01.ユースケース/UC-BL-023 Story Mappingを行う.md
- 画面: SCR-007 ユーザーストーリーマップ
- 段階分割（2026-12-02 ユーザー決定、Issue コメント 7331305800）：第1段＝本計画。第2段 Release Slice は #1126、第3段 変更履歴は #1129、第4段 バージョン管理は #1127、Persona 設定は #1128

## 設計

### 範囲（第1段）

- StoryMap（INF-BL-13）の作成・更新・削除・参照。状態は DRAFT／IN_PROGRESS／PUBLISHED（label: 下書き／編集中／公開）。version（INF のバージョン番号）は文字列カラム mapVersion として保持だけし、バージョン管理の振る舞いは第4段
- StoryMapActivity（INF-BL-14）の作成・更新・削除・並べ替え。personaId は値の保持のみ（Persona マスタが無く検証しない。設定 UI は #1128）
- StoryMapTask（INF-BL-15）の作成・更新（Activity 間の移動を含む）・削除・並べ替え
- StoryMapStory（INF-BL-16、対応表）の配置・削除・並べ替え・Task 間の移動。配置先は既存バックログ項目の参照（複製しない）。1つの Story を複数の Task に配置できる（BR-USM-06）。同一 Task 内の重複配置は 409
- マップ全体（ツリー）の取得：Activity（displayOrder 順）→ Task（同）→ 配置 Story（同、項目のタイトル・ストーリーポイント・状態を解決して返す）
- イベント StoryMapUpdated（EVT-BL-022）を変更操作ごとに発行する（履歴記録は第3段で購読）
- SCR-007 の基本画面：マップ選択・作成、ボード表示（Activity 列→Task→Story カード）、追加・編集・削除・並べ替え（ボタン操作。DnD ライブラリがないため）

### 範囲外（後段）

- Release Slice（#1126）、変更履歴の記録・表示（#1129）、バージョン作成・過去バージョン参照（#1127）、Persona の選択 UI（#1128）、マップ複製、検索、ドラッグ＆ドロップ
- マップ上で新規 Story を作成するフロー（UC 代替フロー6b）は第1段では扱わず、既存項目の配置のみとする（新規作成は既存のバックログ項目作成画面で行う）

### データモデル（spi、requirementBacklog）

- StoryMapStatus 列挙型（DRAFT 下書き／IN_PROGRESS 編集中／PUBLISHED 公開、label()）
- StoryMap：テーブル undecided_ag.story_maps。id、scrumTeamId、productId、mapName、description（TEXT）、creatorEmployeeId、status、mapVersion（文字列、任意）、createdAt、updatedAt、updatedByEmployeeId、@Version Integer。mapName 上限 200（MAP_NAME_MAX_LENGTH）、description 上限 2000
- StoryMapActivity：テーブル undecided_ag.story_map_activities。id、storyMapId、name（上限255）、description（TEXT、上限1000）、personaId（任意）、displayOrder、createdAt、updatedAt、@Version Integer
- StoryMapTask：テーブル undecided_ag.story_map_tasks。id、activityId、name（上限500）、description／expectedOutcome／painPoint／opportunity（TEXT、各上限1000）、displayOrder、createdAt、updatedAt、@Version Integer
- StoryMapStory：テーブル undecided_ag.story_map_stories。id、taskId、backlogItemId、displayOrder、createdAt。UNIQUE (task_id, backlog_item_id)。@Version なし（対応表）
- StoryMapUpdated レコード（spi イベント）：storyMapId、scrumTeamId、actorEmployeeId、occurredAt

### 権限・検証

- productId は requirementBacklog モジュール内に Product の射影がなく導出できないため、作成リクエストで受け取って保持する（検証はしない）。権限と配置 Story の所属は scrumTeamId で判定する
- 編集操作：マップのチームのメンバー（ScrumTeamSubset.isTeamMember）でなければ BacklogItemPermissionDeniedException（403）
- 参照：メンバーまたはステークホルダー（isTeamMember || isStakeholder）でなければ 403
- チームが存在しない場合は 400、マップ／Activity／Task が存在しない場合は 400
- 配置するバックログ項目が存在しない場合は 400、項目の所属チームがマップのチームと異なる場合は 400
- 並べ替えリクエストの ID 集合が既存と一致しない場合は 400
- リクエストの Bean Validation（@NotBlank 等）と長さ上限はサービスでも検証し 400

### API（Command／Query 分離）

- POST /api/v1/story-maps → 201 StoryMapResponse
- PUT /api/v1/story-maps/{mapId} → 200 StoryMapTreeResponse（名称・説明・状態の更新。更新後のボード表示にそのまま使えるようツリーを返す）
- DELETE /api/v1/story-maps/{mapId}（ボディに actorEmployeeId）→ 204。配下の配置・Task・Activity も削除
- GET /api/v1/story-maps?scrumTeamId=&actorEmployeeId= → 200 List<StoryMapResponse>（Query）
- GET /api/v1/story-maps/{mapId}?actorEmployeeId= → 200 StoryMapTreeResponse（Query）
- POST /api/v1/story-maps/{mapId}/activities → 201 StoryMapActivityResponse（displayOrder は末尾に自動採番）
- PUT /api/v1/story-map-activities/{activityId} → 200（名称・説明・personaId）
- DELETE /api/v1/story-map-activities/{activityId} → 204（配下の Task と配置も削除）
- POST /api/v1/story-maps/{mapId}/activities/reorder → 200 StoryMapTreeResponse（activityIds の順序どおりに displayOrder を振り直す）
- POST /api/v1/story-map-activities/{activityId}/tasks → 201 StoryMapTaskResponse
- PUT /api/v1/story-map-tasks/{taskId} → 200（名称・説明・期待結果・Pain Point・Opportunity・所属 Activity の移動）
- DELETE /api/v1/story-map-tasks/{taskId} → 204（配下の配置も削除）
- POST /api/v1/story-map-activities/{activityId}/tasks/reorder → 200 StoryMapTreeResponse
- POST /api/v1/story-map-tasks/{taskId}/stories → 201 StoryMapTreeResponse（backlogItemId を末尾に配置）
- PUT /api/v1/story-map-stories/{placementId} → 200 StoryMapTreeResponse（Task 間の移動。移動先での displayOrder は末尾）
- DELETE /api/v1/story-map-stories/{placementId} → 204
- POST /api/v1/story-map-tasks/{taskId}/stories/reorder → 200 StoryMapTreeResponse（placementIds の順序どおり）
- 例外は StoryMapExceptionHandler で RFC 9457 に変換（403／409／400）

### Flyway

- V20261202110000 で4テーブルを作成

### Frontend

- services/storyMapService.ts：型と API 呼び出し（作成・更新・削除・一覧・ツリー取得、Activity／Task／配置の各操作）
- pages/products/StoryMapBoard.tsx：ルート /products/:productId/scrum-teams/:scrumTeamId/story-maps。マップ選択（Select）と新規作成ダイアログ、ボード（Activity 列を横並び、列内に Task、Task 内に Story カード＝タイトル・SP・状態ラベル）、各要素の追加・編集ダイアログ、削除、左右／上下ボタンでの並べ替え、Story 配置ダイアログ（チームのバックログ項目から選択）、Story の Task 間移動（Select）
- App.tsx にルート追加、BacklogItemList にストーリーマップへの導線ボタンを追加
- 編集 UI は canEdit（チームメンバー）のときだけ表示する

### Tidy First

- 新規ファイルが中心のため、既存ファイルの整理は行わず、コントローラの idOf(String) ヘルパー等の既存規約を最初から適用する

## テストリスト

### Backend small（コマンド系）

- チームメンバーがマップを作成したとき、状態 DRAFT で登録され StoryMapUpdated が発行されること
- マップ名が空白のとき、作成が 400 で拒否されること
- マップ名が200文字を超えるとき、作成が 400 で拒否されること
- チームメンバーでない者がマップを作成したとき、403 で拒否されること
- 存在しないチームへマップを作成したとき、400 で拒否されること
- メンバーがマップの名称・説明・状態を更新したとき、更新され updatedBy が記録されること
- メンバーがマップを削除したとき、配下の Activity・Task・配置も削除されること
- メンバーが Activity を追加したとき、displayOrder が末尾で登録されること
- Activity 名が255文字を超えるとき、追加が 400 で拒否されること
- Activity の並べ替えをしたとき、指定順に displayOrder が振り直されること
- 並べ替えの ID 集合が既存と一致しないとき、400 で拒否されること
- メンバーが Task を追加したとき、displayOrder が末尾で登録されること
- Task を別の Activity へ移動したとき、所属が変わり移動先の末尾になること
- メンバーが既存のバックログ項目を Task に配置したとき、配置が登録されること
- 同じ項目を同じ Task に再配置したとき、409 で拒否されること
- 別チームの項目を配置したとき、400 で拒否されること
- 同じ項目を別の Task にも配置したとき、両方に配置されること（BR-USM-06）
- 配置を別の Task へ移動したとき、移動先に配置され移動元から消えること
- 配置を削除したとき、その配置だけが消えること
- 配置の並べ替えをしたとき、指定順に displayOrder が振り直されること

### Backend small（クエリ系）

- チームのマップ一覧を取得したとき、作成順に返ること
- マップのツリーを取得したとき、Activity・Task・配置が displayOrder 順に並び、配置に項目のタイトル・ストーリーポイント・状態が解決されていること
- ステークホルダーがツリーを取得したとき、参照できること
- チーム外の者がツリーを取得したとき、403 で拒否されること

### Backend medium

- マップを作成し Activity・Task・配置を追加したとき、再取得してツリーが永続化されていること
- マップを削除したとき、配下も含めて削除されていること

### Frontend

- ツリーが表示されたとき、Activity・Task・Story カードが順序どおりに表示されること
- マップを作成したとき、作成 API が呼ばれツリーが再読み込みされること
- Activity を追加したとき、追加 API が呼ばれツリーが再読み込みされること
- 既存項目を Task に配置したとき、配置 API が呼ばれツリーが再読み込みされること
- 編集できない（メンバーでない）とき、追加・編集ボタンが表示されないこと
