# Issue #834 実装計画: UC-BL-034 未決定事項を更新する

## 対象ユースケース（docs/22、AG-02）
- UC-BL-034: 未決定事項の状態を「決定済み」（決定内容を記録）または「却下」（却下理由を記録）に変更する。遷移は未決定からのみ（COND-BL-10）。アクターは従業員・PO（本実装ではチームメンバー）
- 前提: #833 で UndecidedItem エンティティ（decide/reject 実装済み）・参照API・一覧画面が実装済み。本Issueはその上に更新サービス・API・画面を追加する
- ブランチは modulith-learning-833 にスタックする（#833 の PR #1097 がマージされたら develop へリベースして PR を作る）

## 設計
- internal: UpdateUndecidedItemStatusCommand／Service／Request、UndecidedItemCommandController に PATCH /api/v1/undecided-items/{id}/status を追加
  - 対象が存在しない場合は IllegalArgumentException（400）、非メンバーは権限エラー（403）、不正な遷移は IllegalStateException（409）
  - 決定時は決定内容、却下時は却下理由が必須（空は IllegalArgumentException）
- フロント: undecidedItemService.updateUndecidedItemStatus を追加。UndecidedItemSection に未決定の行への「決定する」「却下する」ボタンと入力ダイアログ、一覧に決定内容／却下理由の列を追加

## テストリスト
1. チームメンバーが決定内容を記録して決定済みにしたとき、状態と決定内容が保存されること
2. チームメンバーが却下理由を記録して却下にしたとき、状態と却下理由が保存されること
3. 決定内容が空のとき、更新が拒否されること
4. 決定済みの未決定事項を却下しようとしたとき、状態遷移エラーになること
5. チームメンバーでない従業員が更新したとき、権限エラーになること
6. フロント: 決定ダイアログで決定内容を入力して保存すると更新APIが呼ばれること／決定済みの行には更新ボタンが出ないこと

## 検証
- バックエンド small 全件（--no-build-cache）、フロント全件＋npmBuild
