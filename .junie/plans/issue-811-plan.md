# Issue #811 計画：UC-AS-PERSON-009 従業員の所属組織一覧を取得する

## 調査結果

- UC定義はユースケース一覧のみ（個別のUCファイルなし）。内容は「指定した従業員の所属組織・部署の一覧を取得する」
- 情報 INF-AS-PERSON-003 所属対応表は UC-AS-PERSON-009 を既に関連UCとして含むため、RDRAの変更は不要
- UC-AS-PERSON-009 に紐づく RL ルールは無い（条件一覧に 009 の記載なし）
- 既存実装：AffiliationQuery には findByOrganizationId（#801）と findHistoryByEmployeeId（#810、主所属のみ・履歴用）がある。従業員の所属一覧（主所属・兼務を含む全所属）を返すクエリは無い
- EmployeeApi には GET /{employeeId}/affiliation-history（#810）がある

## 設計（既存パターンの踏襲）

- spi の AffiliationQuery に `findByEmployeeId(SnowflakeId)` を追加する。全所属（主所属・兼務、終了済みを含む）を返す。並び順は findByOrganizationId と同様にリポジトリの返却順とする
- internal/repository の AffiliationRepository に `findByEmployeeId` を追加する（派生クエリ）
- internal/query の AffiliationQueryService に実装を追加する（readOnly トランザクションで委譲）
- internal/employee の EmployeeApi に `GET /api/employees/{employeeId}/affiliations` を追加する。従業員が存在しない場合は空リストを返す（#798・#801・#810 の前例）
- #810 の履歴との違い：履歴は主所属のみを有効開始日時の新しい順に返す。本UCは所属の一覧であり、主所属・兼務の区別なく全件を返す

## テスト

- small：AffiliationQueryServiceTest に findByEmployeeId の委譲テストを追加する
- medium：AffiliationQueryMediumTest に、全所属（兼務・終了済みを含む）が返ること、他の従業員の所属が混ざらないこと、所属が無い従業員は空リストが返ることのテストを追加する

## スコープ外

- 組織名などの解決。orgRole のデータは参照せず、所属情報のみを返す（#801 の前例どおり）

## 結果

- Red確認：テスト追加時点では findByEmployeeId のシンボル不在によるコンパイルエラーになることを確認した
- small：AffiliationQueryServiceTest 4件（新規1件）。全体では 2901件・失敗0・スキップ1（ベースライン2900件＋1件）
- medium：AffiliationQueryMediumTest 6件（新規2件）・失敗0
