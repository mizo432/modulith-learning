# Issue #832 (UC-BL-032) 実装計画

## 対象
UC-BL-032「バックログ項目の状態を変更する」の未実装2遷移を実装する。
他の遷移は実装済み（ChangeBacklogItemStatusCommandService + BacklogItem.changeStatus）。

## 仕様（UC定義・状態遷移表が正本）
| 遷移 | 権限 | 前提条件 |
|------|------|----------|
| ESTIMATED → IN_PROGRESS | チームメンバー全員 | スプリントに割り当てられていること |
| IN_PROGRESS → DONE | チームメンバー全員 | - |
- DONE は終端（戻し遷移なし）。分割による DONE 化（completeForSplit）は対象外
- 成功時は BacklogItemStatusChanged イベントを発行（既存の仕組み）

## テストリスト
1. ESTIMATED の項目をチームメンバーが IN_PROGRESS に変更したとき、状態が IN_PROGRESS になり StatusChanged イベントが発行される
2. ESTIMATED の項目がスプリント未割当のとき、IN_PROGRESS への変更は前提条件エラー（IllegalArgumentException）で状態が変わらない
3. チーム外の従業員が ESTIMATED → IN_PROGRESS を試みたとき、権限エラーで状態が変わらない
4. IN_PROGRESS の項目をチームメンバーが DONE に変更したとき、状態が DONE になりイベントが発行される
5. チーム外の従業員が IN_PROGRESS → DONE を試みたとき、権限エラーで状態が変わらない
6. IN_PROGRESS から READY への変更は許可されていない遷移として IllegalStateException になる
7. DONE から他の状態への変更は IllegalStateException になる（終端）

## 実装
### バックエンド
- BacklogItem.changeStatus: ESTIMATED 分岐に IN_PROGRESS を追加（sprintId が null/EMPTY なら IllegalArgumentException）。IN_PROGRESS 分岐を新設し DONE のみ許可。Javadoc の遷移一覧に2行追加
- ChangeBacklogItemStatusCommandService: ESTIMATED→IN_PROGRESS と IN_PROGRESS→DONE の権限分岐（isTeamMember）を else の前に追加
- テスト: ChangeBacklogItemStatusCommandServiceInProgressTest（small、EstimatedTest の型を踏襲）

### フロントエンド
- backlogItemService.ts: BacklogItemStatus 型に IN_PROGRESS / DONE を追加
- BacklogItemDetail.tsx: 状態ラベル（進行中／完了）と色を追加。開始ボタン（ESTIMATED かつスプリント割当済み かつチームメンバー）、完了ボタン（IN_PROGRESS かつチームメンバー）
- BacklogItemList.tsx: ラベルと色を追加
- テスト: BacklogItemDetail の開始／完了ボタンの表示と操作

## 検証
- backend small: 対象テスト + 全体（ベースライン 2512 件）
- frontend: npm test + npmBuild

## 見込み
約1時間（2026-11-29 17:56 開始）
