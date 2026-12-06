# Issue #806 実装計画: UC-AS-PARTY-ROLE-002 ロール定義を更新する

## 調査結果

- #805 で partyRole に登録系（RoleCommand / RoleCommandImpl / RoleCommandApi、POST /api/roles）を実装済み。更新系はまだ無い。`Role` エンティティに更新メソッドはない
- RDRA の条件で UC-AS-PARTY-ROLE-002 に関連するのは RL-AS-PARTY-ROLE-03 有効期間の整合性のみ。必須項目チェック（RL-02）は UC-001 側だが、更新でも登録と同じ必須項目を要求するのが自然なため、orgRole の更新系と #805 の登録系に合わせて適用する
- orgRole の更新系の型: 対象が存在しない場合は EntityNotFoundException（OrganizationCommandImpl.update）。コマンドは `update(キー, エンティティ)` の形で、API は PUT で 204 を返す

## 進め方

1. `Role` に `update(roleCode, roleName, roleTypeCode, description, validFrom, validTo)` を追加する（roleId は変更しない。割り当ては roleId で参照されるため、コードの変更は安全）
2. `RoleCommand` に `void update(SnowflakeId roleId, Role role)` を追加する
3. `RoleCommandImpl.update` を実装する
   - 対象が存在しない場合は EntityNotFoundException（「Role not found: 」+ roleId）
   - 必須項目チェック（roleCode・roleName・roleTypeCode・validFrom）は登録と同じ IllegalArgumentException
   - RL-AS-PARTY-ROLE-03: validTo が validFrom より前なら IllegalArgumentException
   - ロールコードを変更する場合、他のロールが既に使っているコードなら IllegalStateException（登録と同じメッセージ）
   - 検証を通れば、読み込んだエンティティへ update を適用して保存する
4. `RoleCommandApi` に PUT /api/roles/{roleId} を追加し、204 No Content を返す
5. Tidy First: 対象ファイルに整理すべき箇所は見当たらないため、整理コミットは設けない

## テスト（TDD: Red → Green）

- Small: `RoleCommandImplTest` に更新のケースを追加する。正常更新（項目が反映される）、対象なし、必須項目の不足、有効期間の不整合、コード重複、コード据え置き
- Medium: `RoleCommandImplMediumTest` に更新のケースを追加する。登録→更新→再取得で確認する、未知のIDで例外になる

## 対象外

- ロール変更履歴の記録（#807 UC-AS-PARTY-ROLE-008 の範囲）
