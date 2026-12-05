# Issue #801 計画: UC-AS-ORG-014 組織の所属従業員一覧を取得する

## 前提（実測）

- 所属データは personRole の `Affiliation` エンティティ（employeeId・organizationId・position・isPrimary・validFrom/validTo）が正本。リポジトリ・クエリは無く未使用
- UC-AS-ORG-014 用の画面定義・条件（RL）は存在しない
- personRole.spi は @NamedInterface(propagate=true) + @NullMarked。クエリサービスの前例は `EmployeeEmailQueryService`（internal/query、@Service、@Transactional(readOnly=true)）

## 設計判断（2026-12-05、ユーザー承認 A案）

- personRole の spi に `AffiliationQuery` を新設し、personRole 内にリポジトリと実装を置く
- orgRole の `OrganizationApi` に GET /api/organizations/{organizationId}/employees を追加し、`AffiliationQuery` 経由で取得する。他モジュールのテーブルは直接参照しない
- 返却項目は所属情報（従業員ID・役職・主所属フラグ・有効期間）。従業員名は personRole に公開クエリが無いため含めない
- 組織が存在しない場合は空リスト（#798 の前例）

## 実装

1. `personRole/spi/AffiliationQuery`: `List<Affiliation> findByOrganizationId(SnowflakeId)`
2. `personRole/internal/repository/AffiliationRepository`: JpaRepository + findByOrganizationId
3. `personRole/internal/query/AffiliationQueryService`: リポジトリへ委譲（readOnly）
4. `orgRole/internal/organization/OrganizationApi`: GET /{id}/employees を追加（ID は文字列→SnowflakeId 変換、既存 findById と同じ方式）

## テスト

- Small: AffiliationQueryServiceTest（委譲の検証）、OrganizationApiTest に所属従業員取得の検証を追加
- Medium: AffiliationQueryMediumTest（組織ごとに所属を保存し、対象組織分だけ返ること）

## 結果

- Small（対象）: AffiliationQueryServiceTest 1件・OrganizationApiTest の所属取得1件が成功
- Medium: AffiliationQueryMediumTest 2件が成功
- backend Small 全体: 2812件・失敗0・スキップ1（#800 着地時点の2810件から +2件。モジュール依存検証を含む）
- 実績: 約1.5時間（見込み約1.5時間）。途中で Orca の PTY 上限（256件）に達し、リソースマネージャーから全セッションを終了して復旧した
