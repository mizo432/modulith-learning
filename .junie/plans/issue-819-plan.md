# Issue #819 計画: UC-BL-011 バックログ階層を設定する

## 照合結果（2026-12-01、develop 0a12ba4fb 時点）

- UC-BL-011 定義: Product Goal、Epic、Feature、Story、Task 間の関係を設定する。関連画面 SCR-008（Epic一覧・詳細）、情報 INF-BL-06（バックログ階層）、イベント EVT-BL-008（バックログ階層が設定された）
- INF-BL-06 は対応表: hierarchy_id / parent_item_id（必須）/ child_item_id（必須）/ level（必須）/ created_at
- UC の制約: (1) 循環参照禁止（代替フロー 4a にも循環検出時のエラー表示あり） (2) 階層深度は最大5階層まで（Product Goal > Epic > Feature > Story > Task）
- EVT-BL-008 の属性: 親項目（必須）、子項目（複数選択、必須）、発生日時
- 現行コード: Epic・Product Goal のエンティティは存在しない。BacklogItem に種別（kind）も無い。BacklogItem.parentItemId は分割（#519）由来の子に付くもので、階層設定の概念ではない
- 先行パターン: 項目間の関係は BacklogItemDependency（#540、INF-BL-07）が対応表エンティティ＋コマンド／クエリサービス＋既存コントローラへのエンドポイント追加で実装済み。循環検出（DFS）・同一チーム制約・重複拒否（IllegalStateException→409）も同パターン

## 判断

1. 階層は INF-BL-06 のとおり対応表エンティティ `BacklogHierarchy`（spi）を新設する。BacklogItemDependency と同型（id / parentItemId / childItemId / level / createdAt / versionCol）。BacklogItem.parentItemId（分割由来）は変更しない
2. 子は親を1つだけ持つ（木構造）。テーブルに child_item_id の一意制約を付ける。既に別の親が設定されている子を再度設定しようとした場合は IllegalStateException（409）で拒否する（Feature の割当先競合 409 の先例）
3. level は子の深さ（ルートの項目 = 1）。関係の level には子の深さを保持する。設定・解除のたびに、影響するサブツリーの level を再計算する
4. 深度上限は5。設定時は「親の深さ＋子のサブツリーの高さ」が5を超える設定を拒否する（IllegalStateException、409）
5. 循環禁止。子が親の祖先になる設定（親から親リンクをたどって子に到達する）を拒否する（IllegalStateException、409）。自分自身を子にする指定は IllegalArgumentException（400）
6. 権限はスクラムチームのメンバー（PO・SM を含む）。UC のアクター ACT-02（PO）と ACT-04（開発チーム）に対応する。判定は ScrumTeamSubset の isTeamMember または canChangeStatusBy のどちらかを満たすこと
7. 階層は同一スクラムチーム内の項目同士でのみ設定できる（依存関係の先例）
8. イベントは spi レコード `BacklogHierarchySet`（EVT-BL-008）: parentItemId / childItemIds / scrumTeamId / actorEmployeeId / occurredAt。設定1回につき1回発行する
9. API は依存関係と同型に既存コントローラへ追加する（CQRS 分離を維持）:
   - POST /api/v1/backlog-items/{parentItemId}/hierarchy/children（コマンド）: body {childItemIds, actorEmployeeId}、応答は設定後の階層状態（200）
   - DELETE /api/v1/backlog-items/{parentItemId}/hierarchy/children/{childItemId}（コマンド）: body {actorEmployeeId}、応答は解除後の階層状態（200）
   - GET /api/v1/backlog-items/{backlogItemId}/hierarchy（クエリ）: 親（あれば）と子一覧（タイトル・level つき）
10. フロントエンドは SCR-008（Epic 画面）が未実装のため、バックログ項目詳細（BacklogItemDetail）に階層セクションを追加する。親項目の表示と設定、子項目の一覧・追加・解除を行い、成功時に「バックログ階層を設定しました」を表示する

## Tidy First（実装前に整理する）

BacklogItemDetail.tsx（1585行）に階層セクションを追加する前に、同ファイルから表示部品を3件抽出する。具体的な抽出対象は着手時に確定し、本計画へ追記する。既存テストが無変更で通ることを整理の条件とする

## テストリスト

### バックエンド small（SetBacklogHierarchyCommandService）

- チームメンバーが親と子を指定して階層を設定したとき、関係が保存され level が親の深さ+1 になる
- 複数の子を一度に設定したとき、全ての関係が保存されイベントが1回発行される
- 子が既に別の親を持つとき、設定が拒否される（IllegalStateException）
- 子が親の祖先であるとき、循環として設定が拒否される（IllegalStateException）
- 自分自身を子に指定したとき、設定が拒否される（IllegalArgumentException）
- 親と子が異なるスクラムチームのとき、設定が拒否される（IllegalArgumentException）
- 操作者がチームメンバーでも PO・SM でもないとき、設定が拒否される（BacklogItemPermissionDeniedException）
- 設定後の深さが5を超えるとき、設定が拒否される（IllegalStateException）
- 子にサブツリーがある状態で親の下へ設定したとき、サブツリーの level が再計算される

### バックエンド small（RemoveBacklogHierarchyCommandService）

- 関係が存在する状態で解除したとき、関係が削除され子のサブツリーの level が再計算される
- 関係が存在しないとき、解除が拒否される（IllegalArgumentException）

### バックエンド small（BacklogHierarchyQueryService）

- 階層が設定された項目を参照したとき、親と子一覧（タイトル・level）が返る
- 階層が未設定の項目を参照したとき、親なし・子なしが返る

### バックエンド medium（BacklogHierarchyMediumTest）

- POST で階層を設定したとき、201/200 で階層状態が返り GET で同じ内容が参照できる
- DELETE で解除したとき、GET で親なしになる
- 循環する設定をしたとき、409 が返る

### フロントエンド（BacklogHierarchySection）

- 階層を参照したとき、親項目と子項目の一覧が表示される
- 親項目を設定したとき、サービスが呼ばれ成功メッセージが表示される
- 子項目を追加したとき、サービスが呼ばれ一覧に反映される
- 子項目を解除したとき、サービスが呼ばれ一覧から消える

## 実装するファイル

### バックエンド

- spi/BacklogHierarchy.java（エンティティ、INF-BL-06）
- spi/BacklogHierarchySet.java（イベント、EVT-BL-008）
- internal/BacklogHierarchyRepository.java
- internal/SetBacklogHierarchyCommand.java / SetBacklogHierarchyCommandService.java
- internal/RemoveBacklogHierarchyCommand.java / RemoveBacklogHierarchyCommandService.java
- internal/BacklogHierarchyQueryService.java
- internal/SetBacklogHierarchyRequest.java / RemoveBacklogHierarchyRequest.java
- internal/BacklogHierarchyResponse.java（親・子サマリを含む）
- internal/BacklogItemCommandController.java / BacklogItemQueryController.java（エンドポイント追加）
- db/migration/ag/V20261201093000__add_backlog_hierarchies_table.sql

### フロントエンド

- services/backlogHierarchyService.ts
- pages/products/BacklogHierarchySection.tsx
- pages/products/BacklogItemDetail.tsx（セクション組み込み）

## 見込み

約3時間（2026-12-01 09:32 開始）

## Tidy First 実施内容（FE着手時に確定・実施）
BacklogItemDetail.tsx から表示部品を3件抽出した（描画結果は不変、既存テストで確認する）。
1. ItemStatusChip: ステータスチップ（STATUS_LABELS／STATUS_COLORS の適用）
2. QualityCategoryChip: 品質カテゴリチップ（Tooltip付き）。ヘッダーと Value セクションの2箇所で重複していた描画を統一
3. DependencyEntryList: 依存先・依存元で重複していた一覧描画（削除ボタン付き／なし）を統一
