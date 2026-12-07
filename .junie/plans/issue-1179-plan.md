# Issue #1179 対応計画: Roleエンティティの削除がPostgreSQLで失敗する

## 問題

- Role の単方向 `@OneToMany`（`orgsAssigned` / `empsAssigned`、`@JoinColumn(name = "role_id")`）が原因で、Role を削除すると外部キーを null にする一括更新が発行され、そのパラメータに SnowflakeId の AttributeConverter が適用されず bytea としてバインドされる。PostgreSQL が `bigint = bytea` の型不一致で拒否するため、Role を削除できない
- #805 の Medium テスト作成時に `RoleRepository.deleteAll()` のクリーンアップで発見した

## 方針（2026-12-07 ユーザー決定: B案）

- 割り当て側（RoleAssignmentForEmp / RoleAssignmentForOrg）に `@ManyToOne @JoinColumn(name = "role_id") Role role` を追加し、Role 側のコレクションを `@OneToMany(mappedBy = "role")` に変更する（双方向化。外部キーは割り当て側が保持する）
- Role 削除時に型不一致の一括更新は発行されなくなる。割り当てが残っている Role の削除は外部キー制約で失敗する（割り当てを先に削除するのが正しい振る舞いとする）
- 割り当ての `create()` ファクトリの引数は `SnowflakeId roleId` から `Role role` に変更する。呼び出し元はスタブ API（RoleAssignmentsForEmpApi / RoleAssignmentsForOrgApi）の2件のみで、ダミーの Role を渡すよう合わせて変更する
- A案（Role のコレクション自体を削除する案）は見送った。外部キー制約と参照の型付けを残すため

## 変更内容

### 本体
- `spi/role/Role.java`: 2コレクションを `@OneToMany(mappedBy = "role")` に変更し、不要な JoinColumn import を除去する
- `spi/role/RoleAssignmentForEmp.java`: `roleId` 列を `@ManyToOne Role role` に置き換え、ファクトリの引数を Role に変更する
- `spi/role/RoleAssignmentForOrg.java`: 同上（org への `@ManyToOne` と同じ形に揃える）
- `internal/role/RoleAssignmentsForEmpApi.java` / `RoleAssignmentsForOrgApi.java`: ダミーの Role を生成してファクトリに渡す

### テスト
- Medium テスト `RoleDeletionMediumTest` を新設する（割り当てが無い Role の削除、deleteAll、割り当てが残る Role は削除できないこと）
- #805 / #807 で回避策を入れていた `RoleCommandImplMediumTest` と `RoleChangeHistoryMediumTest` のクリーンアップを `deleteAll()` に復旧する
- ファクトリのシグネチャ変更に伴うテスト側の呼び出し箇所の変更は、修正コミットに含める

## 検証
- Medium: partyRole 配下を実行する（新設の削除テストで Red を確認してから Green にする）
- Small: backend 全体を実行し、回帰が無いことを確認する
