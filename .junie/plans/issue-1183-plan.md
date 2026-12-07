# Issue #1183 対応計画: affiliation テーブルの Flyway マイグレーション追加

## 問題

- personRole の `Affiliation` エンティティに対応する Flyway マイグレーションが無く、Flyway でスキーマを管理する環境では affiliation テーブルが作成されない（#809 の実装中に発見）
- Medium テストは Hibernate の create-drop でスキーマを作るため、テストでは検出できない

## 判断

- version 列と `@Version` は追加しない。理由: relationshipMgmt（AS 領域）のエンティティには `@Version` が1件も無く、楽観ロックを Affiliation にだけ導入すると領域内で不整合になるため。楽観ロックの導入は AS 領域全体の課題として別途扱う
- スキーマ（undecided_as）は既存のルートマイグレーションで作成済みのため、本マイグレーションでは作成しない（#808 の as マイグレーションと同じ扱い）

## 変更内容

- `backend/src/main/resources/db/migration/as/V20261207160000__add_affiliation_table.sql` を追加する
  - 列は Affiliation エンティティの定義に合わせる（affiliation_id BIGINT 主キー、employee_id / organization_id BIGINT NOT NULL、position VARCHAR(50)、is_primary BOOLEAN NOT NULL、valid_from TIMESTAMP NOT NULL、valid_to TIMESTAMP）
  - ag 領域の作成マイグレーションの様式（スキーマ修飾、COMMENT ON）に合わせる

## 検証

- Medium テスト `AffiliationMigrationMediumTest` を新設する（BacklogItemMigrationMediumTest の前例に倣う）
  - affiliation テーブルと列の一式が存在すること（create-drop 経由でエンティティ定義を確認）
  - マイグレーションスクリプトの内容に CREATE TABLE と各列定義が含まれること（Flyway 側の正本の確認）
- あわせて、使い捨ての PostgreSQL へマイグレーション単体を適用し、SQL として成立することを実測する
- Small: backend 全体を実行し、回帰が無いことを確認する
