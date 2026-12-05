# Issue #798 計画: UC-AS-ORG-010 店舗一覧を取得する

## 概要

店舗の一覧取得（Query側）が未実装。Organization の Query 構成（spi にインタフェイス、internal に実装）に倣って新設する。会社コードフィルタ対応（Issue 概要）。

## 設計

- `spi/StoreQuery`（新規）: `findAll()` と `findByCompanyCode(String companyCode)`
- `internal/store/StoreQueryImpl`（新規）: StoreRepository と OrganizationRepository を使用。会社コード→組織を解決し、その organizationId を companyId として店舗を引く。コードに該当する組織が無ければ空リスト（一覧取得のセマンティクス）
- `internal/store/StoreQueryApi`（新規）: GET /api/stores。クエリパラメータ `companyCode` があればフィルタ、無ければ全件
- `StoreRepository` に `findByCompanyId(SnowflakeId)` を追加
- `OrganizationRepository` に `findByOrganizationCode(String)` を追加

## テスト

- Small: StoreQueryImplTest（全件、会社コードでフィルタ、未知のコードは空）、StoreQueryApiTest（パラメータなし／あり）
- Medium: StoreQueryMediumTest（2会社に店舗を用意し、全件と会社コードフィルタと未知コードの空を検証）

## 検証

- 対象テスト（Small／Medium）、backend Small 全体

## 結果

（検証後に追記）

## 結果

- Small（対象）: StoreQueryImplTest 3件、StoreQueryApiTest 2件成功
- Medium: StoreQueryMediumTest 3件成功
- backend Small 全体: 2794件・失敗0・スキップ1（#797 着地時点の2789件から +5件）
- 実績: 約0.9時間（見込み約1時間）
