# Issue #807 実装計画：UC-AS-PARTY-ROLE-008 ロール変更履歴を取得する

## 背景と決定

- ロールには変更履歴の仕組みが無く、RDRA にも履歴の情報項目・UC-008 の条件は無い（#800 組織変更履歴と同じ状況）
- 2026-12-06 にユーザーが A案 を承認：履歴の記録も本 Issue で実装し、#800 と同型にする（Issue コメントに記録）
- 変更者（実行者）はコマンドに情報が渡らないため当面記録しない（#800 と同じ）

## 実装内容

### 新規

- `partyRole/spi/role/RoleChangeHistory`：@Entity（table `role_change_history`）。historyId、roleId、roleName（変更時点のスナップショット、長さ50）、changeType（CREATE／UPDATE の定数）、changedAt、changedBy（nullable）、summary（nullable、長さ500）。OrganizationChangeHistory と同型
- `partyRole/spi/role/RoleChangeHistoryQuery`：`search(roleId, changeType, changedFrom, changedTo)`、変更日時の新しい順
- `partyRole/internal/role/RoleChangeHistoryRepository`：CrudRepository ＋ JpaSpecificationExecutor
- `partyRole/internal/role/RoleChangeHistoryQueryImpl`：Specification で条件検索（PostgreSQL の型推定問題を避けるため JPQL の null 許容パターンを使わない、#800 の知見）

### 変更

- `RoleCommandImpl`：SnowflakeIdGenerator と Clock と履歴リポジトリを注入し、登録で CREATE（概要「ロール定義を登録しました」）、更新で UPDATE（概要「ロール定義を更新しました」）を記録する。記録は保存したエンティティ自身から行う（save の戻り値を使わない）
- `RoleApi`：`GET /api/roles/history` を追加（パラメータ roleId・changeType・from・to、OrganizationApi の findHistory と同型）
- RDRA 情報一覧（.md／.tsv）に INF-AS-PARTY-ROLE-05「ロール変更履歴」を追加する

### Tidy First

- 対象ファイルの import 順などの乱れは #805／#806 で整備済みのため、本 Issue では整理コミットを設けない

## テスト

- Small：RoleCommandImplTest に履歴記録の検証を追加（登録で CREATE、更新で UPDATE、固定 Clock の日時と概要）。既存テストはコンストラクタ引数の追加に合わせて更新
- Medium：RoleChangeHistoryMediumTest を新規作成（登録→履歴1件、更新→履歴追加、roleId で検索、変更タイプで検索）。Role の削除は #1179 の問題があるため deleteAll は使わず、テストごとに一意な ID・コードを使う
- backend Small 全体で回帰確認（ModulithTest・ArchitectureTest を含む）

## スコープ外

- ロール付与（UC-006）・解除（UC-007）の履歴記録（付与系の実装自体が未着手）
- 変更者の記録（コマンドへの実行者情報の伝搬は別途）
