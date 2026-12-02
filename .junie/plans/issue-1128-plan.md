# Issue #1128 計画：UC-BL-023 Story Mappingを行う（Persona設定）

前提：2026-12-02 のユーザー決定（案A）で #852（ペルソナを作成する）→ #1128 の順。#852 は PR #1133 でマージ済み（2026-12-02 15:21）。本 Issue は #827 のサブ Issue。

## 範囲

- Story Map への Persona の設定（INF-BL-19、複数設定可、BR-USM-02、UC-BL-023 基本フロー3・代替フロー3a）
- Activity への Persona の設定の画面対応（バックエンドは第1段で personaId を保持済み。SCR-007 で選択・表示できるようにする）
- SCR-007（ユーザーストーリーマップ、USM-01／USM-02）での Persona 表示・選択

## 設計前提

- Persona の存在検証はしない（第1段の productId、Activity の personaId と同じ扱い。productDiscovery への射影は未構築）。画面では #852 の Persona 一覧 API から選択するため、通常は実在する ID が入る
- 権限は第1段と同じ。編集はチームメンバー（StoryMapSupport.requireEditor）、参照はメンバーとステークホルダー
- 設定・解除では StoryMapUpdated（EVT-BL-022）を発行し、マップの更新情報も touch する（第1段の配置操作と同じ）
- Tidy：新規ファイル中心。既存ファイルの変更は Controller／QueryService／TreeData／TreeResponse／Converter への Persona 追加のみで、既存の conventions に合わせる

## バックエンド

- spi `StoryMapPersona`（テーブル `undecided_ag.story_map_personas`）。StoryMapStory と同じ対応表スタイル（@Table に UNIQUE (story_map_id, persona_id)、@Version なし、@Builder）
- internal `StoryMapPersonaRepository`（findByStoryMapIdOrderByCreatedAtAsc、findByStoryMapIdAndPersonaId）
- コマンド（@Builder record）：`SetStoryMapPersonaCommand`、`RemoveStoryMapPersonaCommand`
- `StoryMapPersonaCommandService`：設定（マップ不存在→400、非メンバー→403、重複→409、保存＋touch＋イベント発行）、解除（マップ不存在→400、非メンバー→403、未設定→400、削除＋touch＋イベント発行）
- リクエスト：`SetStoryMapPersonaRequest`、`RemoveStoryMapPersonaRequest`（personaId・actorEmployeeId ともに @NotBlank）
- API（StoryMapCommandController に追加。戻り値はツリー）
  - POST `/api/v1/story-maps/{storyMapId}/personas` → 201 ツリー
  - DELETE 同パス（body で personaId と actorEmployeeId）→ 200 ツリー
- ツリー拡張：`StoryMapTreeData` に personas を追加、`StoryMapTreeResponse` に `personaIds`（文字列リスト）を追加、`StoryMapQueryService.getTree` で読み込み、`StoryMapResponseConverter` で変換
- Flyway `V20261202180000__add_story_map_personas_table.sql`（backend/src/main/resources/db/migration/ag/）

## テストリスト（backend small、StoryMapPersonaCommandServiceTest）

1. チームメンバーが Persona を設定したとき、対応表が保存され StoryMapUpdated が発行される
2. 存在しないマップに設定したとき、IllegalArgumentException となる
3. チームメンバーでない人が設定したとき、権限エラーとなる
4. 設定済みの Persona を再設定したとき、IllegalStateException となる
5. 設定済みの Persona を解除したとき、対応表が削除され StoryMapUpdated が発行される
6. 未設定の Persona を解除したとき、IllegalArgumentException となる
7. チームメンバーでない人が解除したとき、権限エラーとなる

## テストリスト（backend medium、StoryMapPersonaMediumTest）

1. Persona を設定したとき、ツリーの personaIds に含まれ、解除したとき含まれなくなる
2. 複数の Persona を設定したとき、ツリーの personaIds に設定順で全て含まれる

## フロントエンド

- storyMapService：`StoryMapTree` に `personaIds: string[]` を追加。`setPersona`（POST）と `removePersona`（DELETE）を追加し、どちらも更新後のツリーを返す
- personaService（#852）を再利用して Persona 一覧を取得し、名前の解決に使う。取得に失敗しても画面は表示し続ける
- StoryMapBoard
  - マップ選択行の下に「対象Persona」のチップ一覧（名前表示。編集時はチップの削除で解除）
  - 編集時：未設定の Persona を選ぶ Select と「Personaを設定」ボタン
  - Activity カードに Persona 名のチップを表示
  - Activity 追加・編集ダイアログに Persona の Select（任意、「設定しない」を選べる）を追加し、personaId を送信する

## テストリスト（FE、StoryMapBoard.test.tsx に追加）

1. ツリーの personaIds に対応する Persona 名のチップが表示される
2. Persona を選んで設定したとき、setPersona が呼ばれ更新後のツリーが表示される
3. Persona チップを削除したとき、removePersona が呼ばれる
4. Activity 追加ダイアログで Persona を選んだとき、addActivity に personaId が含まれる

## 見込み

約3時間（〜20:45）。
