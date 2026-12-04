# Issue #1127 UC-BL-023 第4段（バージョン管理）実装計画

## 対象

UC-BL-023「Story Mappingを行う」（#827）の第4段。Story Map の公開、公開済みマップの新バージョン作成（マップ一式の複製）、過去バージョンの参照を実装する。ブランチは modulith-learning-1129（#1129、PR #1161 未マージ）の上に積み重ねる。

## 設計判断（2026-12-04、ユーザー承認。Issue コメントに記録済み）

- Q1=A: Story Map に系列ID（seriesId）を追加し、複製は系列を引き継ぐ。INF-BL-13 にも属性を追加する
- Q2=A: 公開は PO のみ（SCR-007 権限3）。ScrumTeamSubset.isPo で判定する
- Q3=A: PUBLISHED のマップは全ての変更操作を 409 で拒否する（requireEditor に公開済みガードを集約）。再編集は新バージョン作成からのみ
- Q4=A: mapVersion は作成時 null、初回公開で「1」、新バージョン作成で複製元 +1。複製先は DRAFT で新しい番号を持つ
- Q5=A: 公開は変更履歴に UPDATE で記録。新バージョン作成は複製元・複製先の両方に VERSION で記録する
- 一般更新から PUBLISHED へ直接遷移させることは禁止し、公開は専用操作とする

## 実装内容

### バックエンド（requirementBacklog）

1. StoryMap エンティティに seriesId（系列ID）を追加。作成時は自らの id を設定する。Flyway マイグレーションで story_maps に series_id 列を追加し、既存行は id で埋める
2. StoryMapSupport: requireTeamMember（メンバー判定のみ）を分離し、requireEditor はそれに公開済みガード（PUBLISHED は IllegalStateException）を加えたものにする。requirePo を追加する
3. 公開操作: POST /story-maps/{storyMapId}/publish（PublishStoryMapCommand）。PO のみ。PUBLISHED 済みは 409。mapVersion が null なら「1」を設定する。一般更新（UpdateStoryMap）で PUBLISHED へ遷移させる場合は 409
4. 新バージョン作成: POST /story-maps/{storyMapId}/versions（CreateStoryMapVersionCommand）。対象は PUBLISHED のマップのみ（それ以外は 409）。Activity・Task・Story配置・Persona・Release Slice・Slice割り当てを新しい ID で複製し、ID の対応表で参照を張り替える。変更履歴は複製しない。複製元・複製先の両方に VERSION の履歴を記録する。戻り値は新しいマップの ID
5. バージョン一覧: GET /story-maps/{storyMapId}/versions（参照権限）。同じ系列のマップを mapVersion の昇順で返す。StoryMapResponse に mapVersion と seriesId を追加する

### フロントエンド（SCR-007）

- 状態が PUBLISHED でない場合に「公開」ボタン、PUBLISHED の場合に「新しいバージョンを作成」ボタンを表示する
- バージョン一覧から過去バージョンのボードへ切り替えられるようにする。マップのバージョン（mapVersion）を表示する
- PUBLISHED のマップでは編集操作を行えないようにする（canEdit に状態条件を追加）

## 検証

- Small: 公開（PO 権限・二重公開・番号付け）、新バージョン作成（複製の完全性・ID 張り替え・対象外状態の拒否・履歴記録）、公開済みガード、バージョン一覧
- Medium: 公開→新バージョン作成→複製先ツリーの一致と、複製元の不変を確認する
- フロントエンド: ボードのテストに公開・バージョン作成・読み取り専用を追加する

## 結果

- バックエンド: 公開（PO のみ・mapVersion「1」付与）、新バージョン作成（系列 seriesId で管理し、マップ一式を新しい ID で複製。バージョン番号は +1）、バージョン一覧（数値順）を実装した。PUBLISHED マップの変更は 409 で拒否し、一般更新からの公開遷移も禁止した
- フロントエンド: 公開ボタン（PO のみ）、新しいバージョンを作成ボタン、バージョン切り替えセレクト、公開済みマップの読み取り専用化を追加した
- 検証（2026-12-04 実測）: バックエンド Small 全体 2771 件・失敗 0、Medium の StoryMap 系 14 件・失敗 0、フロントエンド 37 suites／387 件（386 pass・1 skip）で npmBuild 成功
- 所要時間: 約2時間（見込み約3時間）
