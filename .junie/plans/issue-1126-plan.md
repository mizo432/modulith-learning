# Issue #1126 UC-BL-023 第2段：Release Slice 実装計画

## 目的・範囲

UC-BL-023「Story Mappingを行う」（#827）の第2段。第1段（Story Map／Activity／Task／Story配置／Persona）の構成を踏襲し、次を実装する。

- Release Slice（INF-BL-17）の作成・更新・削除・並べ替え
- Release Slice への Story 割り当て（INF-BL-18）。Story を別の Slice へ移動できること
- Slice ごとの Story 数・見積もり（ストーリーポイント）合計の表示
- SCR-007 の USM-05（Release Slice）領域

変更履歴（INF-BL-21）は第3段 #1129、バージョン管理は第4段 #1127 の範囲で、本 Issue では扱わない。

## 設計判断（2026-12-04、ユーザー承認済み。Issue コメントにも記録）

- Q1：1つの Story は同じ Story Map 内で最大1つの Release Slice にのみ所属する。別の Slice への割り当ては付け替え（移動）として扱い、同一 Slice への再割り当ては競合エラーにする。Slice ごとの件数・ポイント合計は二重計上しない
- Q2：割り当ては、その Story Map に配置済み（いずれかの Task に配置がある）の Story のみに許可する。配置が無い Story への割り当ては 400 エラーにする
- あわせて要件定義書を更新する：INF-BL-18 へ一意性の注記、UC-BL-023 の代替フロー 8a へ前提条件の明記

## バックエンド設計（第1段の型を踏襲）

### エンティティ（spi）

- `StoryMapReleaseSlice`（INF-BL-17、テーブル `story_map_release_slices`）：StoryMapActivity と同型。id は SnowflakeId、name は必須・最大200文字（INF-BL-17 の定義どおり。Activity の255とは異なる）、description は任意・最大1000文字、displayOrder、createdAt、updatedAt、@Version
- `ReleaseSliceStory`（INF-BL-18、対応表、テーブル `release_slice_stories`）：StoryMapStory と同型。id、releaseSliceId、backlogItemId、createdAt。一意制約は (release_slice_id, backlog_item_id)。`moveTo(sliceId)` を持つ

### リポジトリ（internal）

- `StoryMapReleaseSliceRepository`：findByStoryMapIdOrderByDisplayOrderAsc、deleteByStoryMapId
- `ReleaseSliceStoryRepository`：findByReleaseSliceIdOrderByCreatedAtAsc、findByReleaseSliceIdIn、findByReleaseSliceIdAndBacklogItemId、findByReleaseSliceIdInAndBacklogItemId、deleteByReleaseSliceId、deleteByReleaseSliceIdIn

### コマンド／サービス（internal、第1段と同じ execute 形式・例外規約）

- コマンド：AddStoryMapReleaseSliceCommand／UpdateStoryMapReleaseSliceCommand／DeleteStoryMapReleaseSliceCommand／ReorderStoryMapReleaseSlicesCommand／AssignReleaseSliceStoryCommand／MoveReleaseSliceStoryCommand／RemoveReleaseSliceStoryCommand
- `StoryMapReleaseSliceCommandService`：Slice の追加・更新・削除（配下の割り当てごと削除）・並べ替え。名称・説明の長さ検証はサービス側（第1段踏襲）
- `ReleaseSliceStoryCommandService`：割り当て（Q1 の付け替え・Q2 の配置チェック・同一チーム検証を含む）・移動・解除
- いずれも requireEditor、touchMap、StoryMapUpdated（EVT-BL-022）発行まで第1段と同一
- Story Map 削除時のカスケードに Slice と割り当てを追加する（StoryMapCommandService の削除処理を拡張）

### クエリ

- `StoryMapTreeData` に SliceNode（slice＋割り当て Story の解決済み一覧）を追加し、`StoryMapQueryService.getTree` で Slice と割り当てを読み込む
- `StoryMapTreeResponse` に `releaseSlices` を追加：id／name／description／displayOrder／storyCount／totalStoryPoints／stories（assignmentId／backlogItemId／title／storyPoint／status／statusLabel）。合計は未見積もり（null）を0として合算する
- `StoryMapReleaseSliceResponse` と converter の toReleaseSliceResponse、QueryService の findReleaseSliceById を追加

### REST（StoryMapCommandController へ追加）

- POST /story-maps/{storyMapId}/release-slices → 201 ReleaseSliceResponse
- PUT /story-map-release-slices/{sliceId} → 200 ReleaseSliceResponse
- DELETE /story-map-release-slices/{sliceId} → 204
- POST /story-maps/{storyMapId}/release-slices/reorder → 200 TreeResponse
- POST /story-map-release-slices/{sliceId}/stories → 201 TreeResponse
- PUT /release-slice-stories/{assignmentId} → 200 TreeResponse
- DELETE /release-slice-stories/{assignmentId} → 204
- リクエスト DTO は第1段踏襲（@Data＋@SuppressWarnings("NullAway")、actorEmployeeId は @NotBlank）

### マイグレーション

- `db/migration/ag/V20261204173000__add_story_map_release_slice_tables.sql`：2テーブル＋コメント＋一意制約（第1段 SQL の形式踏襲）

## フロントエンド設計

- `storyMapService.ts`：StoryMapReleaseSlice 型とツリーの releaseSlices、Slice の作成・更新・削除・並べ替え、割り当て・移動・解除の API を追加
- `StoryMapBoard.tsx`（SCR-007）：USM-05 領域として Slice セクションを追加する。各 Slice に名称・説明・Story 数・ポイント合計と割り当て済み Story を表示し、Slice の追加・編集・削除・並べ替え、配置済み Story の割り当て・別 Slice への移動・解除を既存の操作形式（ボタン／フォーム）で行えるようにする

## Tidy First（実装前の整理、触るファイルのみ）

1. StoryMapQueryService：`java.util.HashMap` の完全修飾を import へ直す
2. StoryMapResponseConverter：toTreeResponse 内の StoryNode 構築を private メソッドへ抽出し、SliceNode 構築を追加しやすくする

## テスト（TDD：先にテストを書き Red を確認してから実装）

- Small：StoryMapReleaseSliceCommandServiceTest、ReleaseSliceStoryCommandServiceTest（付け替え・配置なしエラー・権限・並べ替え・削除カスケード）、StoryMapQueryServiceTest への Slice 検証追加
- Medium：StoryMapReleaseSliceMediumTest（API 経由の一連の操作とツリーの件数・合計）
- FE：StoryMapBoard.test.tsx へ Slice 表示・操作の検証を追加
- 受け入れ確認：backend small 全体、agiloom medium、frontend テストと npmBuild

## 結果

（完了時に追記）

## 結果（2026-12-04 完了）

- バックエンド: StoryMapReleaseSlice（INF-BL-17）・ReleaseSliceStory（INF-BL-18）のエンティティ／リポジトリ／コマンド／サービス／REST を実装。割り当ては同一マップ内で1 Story 1 Slice（Q1=A：他 Slice への割り当ては付け替え、同一 Slice は 409）、配置済み Story のみ割り当て可（Q2=A：未配置は 400）。マップ削除・Slice 削除のカスケード、ツリー取得への Slice 集計（件数・ポイント合計）を含む。Flyway マイグレーション V20261204173000 を追加
- RDRA: INF-BL-18 と UC-BL-023 代替フロー 8a に設計判断（Q1=A／Q2=A）を追記
- フロントエンド: storyMapService に Slice 系 API を追加し、SCR-007 に Release Slice（USM-05）領域（追加・編集・削除・並べ替え・割り当て・移動・解除、件数とポイント合計の表示）を実装
- 検証（実測）: バックエンド Small 2761件・失敗0・スキップ1／Medium は StoryMap 系 7件（うち Release Slice 3件）・失敗0／フロントエンド 37スイート 383件（382成功・1スキップ）、npmBuild 成功
- 所要時間: 約1時間25分（見込み約4時間）
