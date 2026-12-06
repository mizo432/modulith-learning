# Issue #810 実装計画: UC-AS-PERSON-008 部署変更履歴を取得する

## 調査結果

- RDRA（AS-PERSON-ROLE 人ロール）では、UC-AS-PERSON-008 の情報源は INF-AS-PERSON-03「所属対応表」で、関連 UC に UC-008 が既に含まれている。履歴専用の情報項目は無く、所属対応表そのものが履歴を表す
- 画面は SCR-AS-PERSON-005「部署変更履歴」
- #809（UC-AS-PERSON-007）で、所属変更は現在の主所属を終了（validTo を設定）して新しい主所属を作成する形で実装済み。したがって従業員の主所属の一覧（終了済みを含む）がそのまま部署変更履歴になる
- `AffiliationQuery`（personRole spi）は現在 `findByOrganizationId` のみ。リポジトリには `findByEmployeeIdAndIsPrimaryTrue`（終了済みを含む）が既にある
- 履歴の記録専用エンティティは新設しない（#800・#807 と違い、所属対応表が期間を持つ履歴そのものであるため）。RDRA の変更も不要

## 実装内容

- `AffiliationQuery#findHistoryByEmployeeId(SnowflakeId)` を追加する
  - 従業員の主所属を全件（終了済みを含む）返し、有効開始日時の新しい順（同点の場合は所属IDの降順）に並べる
- `AffiliationQueryService` に実装する。既存のリポジトリメソッド `findByEmployeeIdAndIsPrimaryTrue` を使い、並べ替えはサービス側で行う
- `EmployeeApi` に `GET /api/employees/{employeeId}/affiliation-history` を追加する（AffiliationQuery を注入）。従業員が存在しない場合は空リスト（#798・#801 の前例）

## テスト

- Small: `AffiliationQueryServiceTest` に履歴取得のテストを追加する（新しい順への並べ替え、所属が無い場合は空）
- Medium: `AffiliationQueryMediumTest` に履歴取得のテストを追加する（終了済みを含む主所属だけが新しい順に返ること、他の従業員・主所属でない所属は含まないこと）

## 対象外

- 従業員の所属組織一覧（UC-AS-PERSON-009、#811）と組織の所属従業員一覧（UC-AS-PERSON-010、#812）は別 Issue
- affiliation テーブルの Flyway 未整備は #1183 で対応する
