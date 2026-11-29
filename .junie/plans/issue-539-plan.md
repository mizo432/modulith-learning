# Issue #539 計画：フィーチャー追加機能の frontend 実装

## 前提（実測済み）
- backend API は #538 で実装済み：GET /api/v1/features?scrumTeamId=、GET /api/v1/features/{id}、POST /api/v1/features、PUT /api/v1/features/{id}、DELETE /api/v1/features/{id}（body 必須）、POST / DELETE /api/v1/features/{featureId}/backlog-items/{backlogItemId}（body に scrumTeamId・actorEmployeeId）
- FeatureResponse：id / name / description / status（PLANNED・IN_PROGRESS・DONE）/ statusLabel / scrumTeamId / backlogItemIds / completedStoryPoints / totalStoryPoints / progressPercentage
- frontend に feature のコードは無い。ページは pages/products/ 配下、ルートは /products/:productId/scrum-teams/:scrumTeamId/ 配下が既存パターン

## 懸念事項への決定（既存 UI パターンに合わせて決定）
1. 一覧表示方法 → リスト形式（BacklogItemList / ProductList と同じテーブル形式）
2. 割当 UI → チェックボックス式モーダル（ドラッグ＆ドロップは導入しない）
3. 進捗表示 → プログレスバー＋数値（API の progressPercentage を使用）
4. 大量アイテム時の性能 → 割当モーダルはチームのバックログアイテム一覧をそのまま表示する。仮想化などの対策は今回入れず、必要になれば別 Issue とする

## 実装範囲
- services/featureService.ts（型＋CRUD＋割当/解除。DELETE は body 付き）
- pages/products/FeatureList.tsx（一覧、作成・編集モーダル、削除確認、進捗バー、ステータスバッジ）
- pages/products/FeatureDetail.tsx（詳細、ステータス変更、割当済みアイテム一覧、割当モーダル、解除）
- App.tsx にルート追加：.../scrum-teams/:scrumTeamId/features と .../features/:featureId
- BacklogItemList ヘッダーにフィーチャー一覧への導線を追加
- テスト：featureService.test.ts、FeatureList.test.tsx、FeatureDetail.test.tsx

## テストリスト
- フィーチャー一覧を取得したとき、名前・ステータス・進捗が表示される
- フィーチャーを作成したとき、作成 API が呼ばれ一覧に反映される
- フィーチャーを削除したとき、確認後に削除 API が呼ばれる
- 詳細画面を開いたとき、割当済みバックログアイテムが表示される
- 割当モーダルでアイテムを選んで保存したとき、割当 API が呼ばれる
- 割当済みアイテムを解除したとき、解除 API が呼ばれる
- ステータスを変更したとき、更新 API が新しいステータスで呼ばれる

## 検証
- npm test（対象テスト＋全体）
- CI=true ./gradlew :frontend:npmBuild
