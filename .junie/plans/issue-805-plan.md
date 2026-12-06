# Issue #805 実装計画: UC-AS-PARTY-ROLE-001 ロール定義を登録する

## 調査結果

- 対象は partyRole モジュール（`undecided.association.relationshipMgmt.partyRole`）。`spi/role/Role` エンティティ（roleId、roleCode（一意）、roleName、roleTypeCode、description、validFrom、validTo）と `create(...)` ファクトリは既にある
- `internal/role/RoleApi` はダミーを返す GET スタブのみで、登録機能はない。`RoleRepository` は素の CrudRepository。partyRole にはテストがまだ無い
- RDRA の条件（AS-PARTY-ROLE の条件一覧）: RL-AS-PARTY-ROLE-01 ロール定義ID一意性、RL-AS-PARTY-ROLE-02 必須項目入力チェック、RL-AS-PARTY-ROLE-03 有効期間の整合性（有効開始日 ≤ 有効終了日）。いずれも UC-AS-PARTY-ROLE-001 に関連する
- ロール種類（RoleType）はマスターエンティティだが、Role 側は文字列コードで保持し外部キー参照はない。種類コードの存在チェックは条件に含まれないため対象外とする

## 進め方（orgRole の登録系（#797 店舗登録）の型に合わせる）

1. `internal/role/RoleCommand` インターフェース（`void insert(Role role)`）を新設する
2. `internal/role/RoleCommandImpl`（@Service）を新設する
   - RL-AS-PARTY-ROLE-02: roleCode・roleName・roleTypeCode が null または空、validFrom が null の場合は IllegalArgumentException（メッセージは orgRole の型に合わせ英語で「roleCode is required」等）
   - RL-AS-PARTY-ROLE-03: validTo が validFrom より前の場合は IllegalArgumentException
   - RL-AS-PARTY-ROLE-01: roleId が既に存在する場合と、roleCode が既に存在する場合は IllegalStateException。後者のために `RoleRepository` へ `existsByRoleCode(String)` を追加する（roleId は CrudRepository の existsById を使う）
   - 検証を通れば保存する
3. `internal/role/RoleCommandApi`（@RestController、`/api/roles`）を新設し、POST で登録して 201 Created（Location は `api/roles/{roleId}`）を返す。CQRS のため照会側の RoleApi とは分ける（orgRole の StoreCommandApi と同じ型）
4. Tidy First: 対象ファイルに整理すべき箇所は見当たらないため、整理コミットは設けない

## テスト（TDD: Red → Green）

- Small: `internal/role/RoleCommandImplTest`（Mockito）。正常登録、必須項目の不足（roleCode・roleName・roleTypeCode・validFrom）、有効期間の不整合、roleCode の重複、roleId の重複
- Medium: `internal/role/RoleCommandImplMediumTest`。登録後に取得して項目を確認する、roleCode 重複で例外になる

## 対象外

- ロール定義の更新（#806）、変更履歴（#807）
- ロール種類コードの存在チェック（条件に含まれない）
