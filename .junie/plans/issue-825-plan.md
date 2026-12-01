# Issue #825 実装計画：UC-BL-021 要求の関連を設定する

## 概要

- 対象 UC: UC-BL-021「要求の関連を設定する」（AG-02、関連 BUC は BUC-BL-06、優先度 中）
- UC の起点画面は SCR-010（Product Backlog）だが、関連の確認・設定は項目の詳細で行うため、実装は SCR-011（BacklogItemDetail）のセクションとする（#823 リファインメントの前例に倣う。PR 本文に相違として明記する）
- 設計判断（2026-12-02、ユーザー決定・案A）：関連付け（INF-BL-07）を新規テーブルで実装する。関連種別は UC の制約どおり 類似／参照／依存 の3種で、いずれも記録専用の関連とする。着手制御（依存先が DONE になるまで着手不可）を持つ既存の依存関係（#540、EVT-BL-014）とは併存させる
- INF-BL-07 の属性定義：relation_id（PK）／source_item_id／target_item_id／relation_type／description（任意）／created_at
- 後置条件：項目関連付け（INF-BL-07）が登録され、イベント EVT-BL-015「要求の関連が設定された」が発行される

## 設計（Backend）

- spi 列挙型 `BacklogItemRelationType`：SIMILAR（類似）／REFERENCE（参照）／DEPENDENCY（依存）。`label()` を持つ
- spi エンティティ `BacklogItemRelation`（テーブル `undecided_ag.backlog_item_relations`）：id、sourceItemId、targetItemId、relationType、description（TEXT、任意）、createdBy、createdAt、`@Version version_col`（BacklogItemDependency と同じ形）
- spi イベント record `RequirementRelationSet`（EVT-BL-015）：relationId、sourceItemId、targetItemId、relationType、scrumTeamId、actorEmployeeId、occurredAt
- internal リポジトリ `BacklogItemRelationRepository`：findBySourceItemId、findByTargetItemId、findBySourceItemIdAndTargetItemIdAndRelationType
- `AddBacklogItemRelationCommandService` の検証順：起点項目の存在（400）→ 対象項目の存在（400）→ 自己関連の禁止（400）→ 同一スクラムチーム内のみ（400）→ 権限はチームメンバー（403、BacklogItemPermissionDeniedException）→ 同じ対象・同じ種別の重複（409、IllegalStateException）。保存後にイベントを発行する
- `RemoveBacklogItemRelationCommandService`：関連を ID で取得（無ければ 400）。パス項目が関連の起点か対象のどちらかであること（でなければ 400）。権限はパス項目のチームでチームメンバー（403）。削除する
- `BacklogItemRelationQueryService`：起点の関連と対象としての関連を合わせ、相手項目のタイトルを付けて作成順に返す
- エンドポイント（依存関係の形に合わせ、POST／DELETE は最新の一覧を 200 で返す）：
  - `POST /api/v1/backlog-items/{backlogItemId}/relations`（Command）
  - `DELETE /api/v1/backlog-items/{backlogItemId}/relations/{relationId}`（Command、body に actorEmployeeId）
  - `GET /api/v1/backlog-items/{backlogItemId}/relations`（Query）
- Flyway `V20261202060000` でテーブルを作成する（新しいテーブルのため BacklogItemMigrationMediumTest の期待カラム一覧への追加は不要）

## 設計（Frontend）

- `services/backlogRelationService.ts` を新設（階層セクションの専用サービスと同じ形）：getRelations、addRelation、removeRelation
- `pages/products/BacklogItemRelationSection.tsx`：props は階層セクションと同じ形（backlogItemId、teamItems、actorEmployeeId、canEdit、onSuccess、onError）。一覧は方向（この項目から／この項目へ）・種別チップ・相手タイトル・説明を表示。追加フォームは対象セレクト・種別セレクト・説明入力。削除ボタンは canEdit のときだけ表示
- `BacklogItemDetail.tsx` に ChangeHistorySection の後ろへ配線する

## テストリスト

Backend（small）：

1. チームメンバーが関連を設定したとき、関連が保存され EVT-BL-015 が発行される
2. 類似／参照／依存の各種別で関連を設定したとき、それぞれ保存される
3. 対象の項目が存在しないとき、関連は設定されずエラーになる
4. 自分自身を対象に関連を設定したとき、エラーになる
5. 別のチームの項目を対象にしたとき、エラーになる
6. チームメンバーでない従業員が関連を設定したとき、権限エラーになる
7. 同じ対象に同じ種別の関連が既にあるとき、重複エラーになる
8. 関連を削除したとき、その関連が削除される
9. パス項目と関係のない関連を削除しようとしたとき、エラーになる
10. 関連を取得したとき、起点の関連と対象としての関連の両方が相手のタイトル付きで返る
11. 関連が無い項目の関連を取得したとき、空の一覧が返る

Backend（medium）：

12. 関連を設定して取得したとき、DB に保存された関連が返る

Frontend：

13. 関連セクションを表示したとき、関連の一覧（種別と相手タイトル）が表示される
14. 関連が無いとき、「関連はありません」と表示される
15. 対象と種別と説明を選んで保存したとき、関連が追加され成功が通知される
16. 削除ボタンを押したとき、その関連が一覧から消える
17. 編集できないユーザーには追加フォームと削除ボタンが表示されない

## Tidy First（実装前の整理）

1. `BacklogItemCommandController` に `idOf(String)` ヘルパーを追加し、依存関係エンドポイントの `SnowflakeId.of(Long.parseLong(...))` を置き換える（Query 側は #824 で実施済みの形にそろえる）。新規の関連エンドポイントは最初からヘルパーを使う
2. 実装時に触る範囲で小さな整理があれば追加で行い、PR 本文に記録する

## 検証

- Backend small 全件、medium は BacklogItemRelationMediumTest を対象実行
- Frontend は対象スイート → 全件（react-scripts test）→ `:frontend:npmBuild`
