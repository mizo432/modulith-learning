# Issue #521 実装計画：バックログアイテム分割の frontend

## backend 契約（develop で実測）
- `POST /api/v1/backlog-items/{backlogItemId}/split`、body `{actorEmployeeId, children: [{title, storyPoint}]}`
- レスポンス 200：`{parent: BacklogItemResponse, children: BacklogItemResponse[]}`
- 権限：チームの PO または SM のみ（`ScrumTeamSubset.canChangeStatusBy`）。違反時は権限エラー
- 親の StoryPoint が 13 以上であること。子は 1〜20 件（backend の上限は 20）
- 子のタイトルが null の場合は親のタイトルを引き継ぐ。子は SUGGESTED で作成され、親は DONE になる
- **子の SP 合計が親と等しいかの検証は backend に無い**ため、Issue の指定どおり frontend で検証する

## 懸念事項への決定
1. 分割ボタンの配置：バックログアイテム詳細画面の StoryPoint セクション付近に置く。表示条件は「PO/SM（既存の `isPoOrSm` 判定を再利用）かつ StoryPoint 13 以上かつ DONE でない」。一覧画面には置かない（詳細で SP を確認しながら分割するのが自然なため）
2. 分割数の入力方法：数値入力（最小2＝Issue 指定、最大20＝backend 上限）。変更すると子の入力行が動的に増減する
3. SP の分配 UI：各行にタイトル入力と StoryPoint セレクト（Fibonacci の `STORY_POINT_VALUES`）を置き、現在の合計と親 SP との差分を常時表示する。合計が一致しない場合は理由を表示して分割実行ボタンを無効化する
4. モバイル対応：ダイアログは `fullWidth` とし、行は縦積みレイアウトにする（既存ダイアログと同じ MUI 構成）
5. 分割後の一覧更新：詳細画面では親アイテムを再読込して DONE 状態を反映し、成功メッセージを表示する。子アイテムはバックログ一覧に戻れば SUGGESTED で確認できる

## テストリスト
- PO で StoryPoint 13 以上のアイテムを開いたとき、分割ボタンが表示される
- StoryPoint 13 未満のアイテムを開いたとき、分割ボタンが表示されない
- PO/SM でないユーザーが開いたとき、分割ボタンが表示されない
- 分割ダイアログで子の StoryPoint 合計が親と等しいとき、分割APIが呼ばれ成功メッセージが表示される
- 分割ダイアログで子の StoryPoint 合計が親と等しくないとき、エラーが表示され分割APIが呼ばれない
- 分割数を変更したとき、子の入力行の数が変わる
- サービス：splitBacklogItem が POST /v1/backlog-items/{id}/split に actorEmployeeId と children を渡す

## 実装
1. `frontend/src/services/backlogItemService.ts` に `splitBacklogItem` と型（`SplitBacklogItemChildRequest`、`SplitBacklogItemResponse`）を追加
2. `frontend/src/pages/products/BacklogItemDetail.tsx` に分割ボタンと分割ダイアログを追加
3. テスト：`backlogItemService.test.ts` への追加と、分割専用の `BacklogItemDetailSplit.test.tsx` を新規作成（既存詳細テストへの影響を避ける）
4. 検証：対象 jest → 全体 `npm test` → `CI=true ./gradlew :frontend:npmBuild`
