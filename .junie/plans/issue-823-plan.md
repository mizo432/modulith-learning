# Issue #823 計画：UC-BL-018 バックログリファインメントを行う

## UC の要点（docs/22 の UC-BL-018、EVT-BL-020、SCR-010 で確認）
- アクター：ACT-02（PO）、ACT-04（開発チーム）。SCR-010 制約：バックログの編集は PO と開発者のみ
- 基本フロー：Product Backlog（SCR-010）で項目を選択 → 「リファインメント」ボタン → 説明・分割・受入条件・依存関係・準備状況を確認・修正 → 保存 → 項目更新 → 完了メッセージ
- 後置条件：EVT-BL-020「バックログリファインメントが完了した」発行（属性は ID・発生日時・項目ID と最小）
- 制約：リファインメント完了後、準備状況が更新される

## 現状
- 説明編集・分割（#521）・受入条件（#821）・依存関係（#540）・業務ルール（#820）は実装済みで、詳細画面に集約されている
- リファインメント完了の操作・イベント発行・準備状況の記録は未実装（refine のコードなし）

## 設計判断
- 準備状況の更新は、状態（BacklogItemStatus）遷移ではなく BacklogItem への refinedAt（リファインメント完了日時）の記録とする。状態遷移は既存の状態変更 UC が担い、READY 等への強制遷移は既存ルールと競合するため
- リファインメント完了は繰り返し可能とする（スクラムのリファインメントは反復作業）。再完了で refinedAt を更新しイベントを再発行する。状態による制限は UC に記載がないため設けない
- 権限はスクラムチームメンバー（ScrumTeamSubset.isTeamMember）。PO・開発者は含まれ、ステークホルダーのみは含まれない（SCR-010 の編集権限と一致）
- エンドポイント：POST /api/v1/backlog-items/{backlogItemId}/refinement（Command コントローラ側）。{actorEmployeeId} を受け、更新後の BacklogItemResponse を 200 で返す（#820 の業務ルール登録と同じ形）
- イベント：spi レコード BacklogRefinementCompleted（EVT-BL-020、backlogItemId・actorEmployeeId・occurredAt）
- Flyway：backlog_items に refined_at を追加。BacklogItemMigrationMediumTest の期待カラム一覧もあわせて更新する（#820 の教訓）
- FE：詳細画面に RefinementSection を置く。UC は SCR-010 起点だが、確認・修正の実体は詳細画面の各セクションにあるため、完了ボタンと完了日時は詳細画面に置く（SCR-011 系の既存判断と同様、PR に明記）

## Tidy（実装前）
- Backend：BacklogItem の更新系メソッドで重複する updatedAt 設定まわりを確認し、あれば共通化する
- Frontend：BacklogItemDetail のセクション配置に合わせ、RefinementSection を独立コンポーネントとして切り出す前提で既存セクションの見出し構成をそろえる

## テストリスト
### Backend small（CompleteBacklogRefinementCommandServiceTest）
1. チームメンバーがリファインメントを完了したとき、項目の refinedAt が現在時刻で設定され、BacklogRefinementCompleted イベントが発行される
2. チームメンバーでない従業員がリファインメントを完了しようとしたとき、PermissionDeniedException が発生し refinedAt は設定されない
3. 存在しない項目のリファインメントを完了しようとしたとき、IllegalArgumentException が発生する
4. 既に完了済みの項目のリファインメントを再度完了したとき、refinedAt が新しい時刻に更新され、イベントが再度発行される

### Backend medium（RefinementMediumTest）
1. リファインメントを完了したとき、refinedAt が DB に永続化され再読み込みで確認できる
2. スキーマ検証（BacklogItemMigrationMediumTest）に refined_at を追加し通過する

### Frontend（RefinementSection.test.tsx）
1. refinedAt がある項目を表示したとき、リファインメント完了日時が表示される
2. refinedAt がない項目を表示したとき、未実施と表示される
3. リファインメント完了ボタンを押したとき、completeRefinement が呼ばれ、完了メッセージと更新された日時が表示される

## 手順
1. docs コミット（本計画）
2. Backend Tidy → テスト（Red）→ 実装（Green）→ medium テスト
3. Frontend Tidy → テスト（Red）→ 実装（Green）
4. 全件検証（backend small、FE npm test + npmBuild）→ push → PR（Closes #823）→ CI 確認
