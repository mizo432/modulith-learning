# Issue #833 実装計画: UC-BL-033 未決定事項を追加する

## 対象ユースケース（docs/22、AG-02）
- UC-BL-033 追加：タイトル（必須）・カテゴリ（必須、VAR-BL-05: 機能/設計/実装/テスト/その他）・詳細（任意）を登録し、状態「未決定」で保存する（INF-BL-25 未決定一覧、BR-BL-06）
- 関連: UC-BL-034 更新（未決定→決定済み＝決定内容を記録／未決定→却下＝却下理由を記録、COND-BL-10）、UC-BL-035 参照（一覧・詳細）。本Issueでは追加＋参照の基盤（エンティティ・一覧/詳細取得）まで実装し、状態更新は #834、参照の過不足は #835 で扱う
- 画面: SCR-010 Product Backlog（スクラムチーム単位）

## 設計
- spi: `UndecidedItem` エンティティ（テーブル undecided_ag.undecided_items）、`UndecidedItemStatus`（UNDECIDED/DECIDED/REJECTED）、`UndecidedItemCategory`（FUNCTION/DESIGN/IMPLEMENTATION/TEST/OTHER）
  - 属性: id、scrumTeamId、title（必須・最大200文字）、category、details（TEXT・任意）、status、decisionContent（TEXT）、rejectionReason（TEXT）、creatorEmployeeId、createdAt、updatedAt、version
  - 生成時の検証: タイトル必須・カテゴリ必須（IllegalArgumentException）
- internal: UndecidedItemRepository、CreateUndecidedItemCommand／Service／Request、UndecidedItemQueryService、UndecidedItemResponse／Converter、UndecidedItemCommandController（POST /v1/scrum-teams/{scrumTeamId}/undecided-items → 201）、UndecidedItemQueryController（GET /v1/scrum-teams/{scrumTeamId}/undecided-items、GET /v1/undecided-items/{undecidedItemId}）、UndecidedItemExceptionHandler（RFC 9457）
- 権限: 登録・参照ともスクラムチームメンバー（ScrumTeamSubset.isTeamMember）。非メンバーは権限エラー
- Flyway: V20261129190000__add_undecided_items_table.sql（db/migration/ag/）
- フロント: services/undecidedItemService.ts、pages/products/UndecidedItemSection.tsx（BacklogItemList に組み込み。一覧表示＋追加ダイアログ）

## テストリスト
1. チームメンバーがタイトルとカテゴリを指定して登録したとき、未決定（UNDECIDED）状態で保存されること
2. タイトルが空のとき、登録が拒否されること
3. カテゴリが未指定のとき、登録が拒否されること
4. チームメンバーでない従業員が登録したとき、権限エラーになること
5. チームメンバーが一覧を取得したとき、登録した未決定事項が含まれること
6. フロント: 追加ダイアログで入力して保存すると create が呼ばれること／タイトル未入力では保存できないこと

## 検証
- バックエンド small 全件（--no-build-cache）、フロント全件＋npmBuild
