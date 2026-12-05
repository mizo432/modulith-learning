# Issue #800 UC-AS-ORG-013 組織変更履歴を取得する 計画

## 前提（2026-12-05 調査）

- orgRole には変更履歴のエンティティ・テーブルが無く、更新（#795）・無効化（#796）・階層変更（#799）はいずれも履歴を記録していない
- 情報一覧に UC-AS-ORG-013 に対応する情報項目が無い。条件一覧に UC-AS-ORG-013 の RL は無い
- 画面 SCR-AS-ORG-009（組織変更履歴）：履歴ID、組織名、変更タイプ（登録／更新／無効化／階層変更）、変更日時、変更者、変更内容の概要。検索条件は組織ID・変更日時の範囲・変更タイプ

## 決定（2026-12-05、ユーザー承認 A案）

- 履歴エンティティと記録の仕組みを新規に実装し、既存の変更操作（更新・無効化・階層変更）に記録を組み込み、検索条件付きの取得APIまでを本Issueで実装する
- 「登録」（CREATE）の記録は組織登録 UC-AS-ORG-001 の実装時に組み込む（本Issueの対象外）
- 変更者はコマンドに実行者情報が無いため当面記録しない（null）
- RDRA 情報一覧に INF-AS-ORG-08「組織変更履歴」を追加する

## 設計

- `spi/OrganizationChangeHistory` エンティティ（テーブル organization_change_history、スキーマは Organization と同じ）
  - historyId、organizationId、organizationName（変更時点の名称スナップショット）、changeType（CREATE／UPDATE／DEACTIVATE／HIERARCHY_CHANGE の文字列定数）、changedAt、changedBy（@Nullable、当面 null）、summary（@Nullable）
- `internal/organization/OrganizationChangeHistoryRepository`（CrudRepository＋条件付き検索 @Query、changedAt 降順）
- 記録：`OrganizationCommandImpl` に履歴リポジトリ、SnowflakeIdGenerator、Clock を注入し、update／deactivate／changeParent の保存後に履歴を1件記録する。概要は「組織情報を更新しました」「組織を無効化しました」「親組織を変更しました」
- 取得：`spi/OrganizationChangeHistoryQuery#search(organizationId, changeType, from, to)`（全て @Nullable、null は条件なし）＋ Impl。API は `OrganizationApi` に GET /api/organizations/history を追加（クエリパラメータは任意）

## テスト方針

- Small：OrganizationCommandImplTest に履歴記録の検証3件（更新・無効化・階層変更。Clock は固定、ID はモック）を追加。OrganizationChangeHistoryQueryImplTest（委譲）1件、OrganizationApiTest（GET /history）2件を新規作成
- Medium：OrganizationChangeHistoryMediumTest を新規作成し、変更操作で履歴が記録されることと検索条件（組織ID・変更タイプ）を検証する

## 対象外

- CREATE の記録（UC-AS-ORG-001 実装時）
- 変更者の記録（実行者を扱う仕組みが入った時点）
- ページネーション（画面側の表示制約として扱い、API は全件を新しい順に返す）

## 結果

- Small（対象）: 履歴記録3件・Query委譲1件・API 2件を追加し成功
- Medium: OrganizationChangeHistoryMediumTest 3件と OrganizationCommandMediumTest が成功
- backend Small 全体: 2810件・失敗0・スキップ1（#799 着地時点の2804件から +6件）
- 実績: 約2.7時間（改訂見込み約2.5時間）
- 実装中の調整: 検索は JPQL の `:param is null` が PostgreSQL で型推論できず失敗したため Specification に変更。履歴記録はモックの save 戻り値に依存しないよう変更後のエンティティから記録する形にした
