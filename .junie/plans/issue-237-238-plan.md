# Issue #237 / #238 実装計画（テスト追加）

## 状況

- UC-01（データベース一覧取得）と UC-02（スキーマ一覧取得）は `supporting/databaseDef` に実装済み
  - `GET /do/databases` → `DatabaseMetadataService.listDatabases()`
  - `GET /do/databases/{databaseName}` → `listSchemas(databaseName)`
  - メタデータは Caffeine で5分キャッシュ（NFR-DB-001 / NFR-DB-002）
- ただし databaseDef を対象にしたテストが存在しないため、テストを追加して両 Issue を完了させる（2026-11-29 ユーザー決定「テストは足して」）

## テストリスト

### DatabaseMetadataServiceMediumTest（medium、Testcontainers PostgreSQL）

- データベース一覧を取得したとき、接続中のデータベースが含まれ、その説明は製品名で始まる
- スキーマ一覧を取得したとき、コメントを持つスキーマはカナ名（";"まで）と説明（";"以降）に分割されて返る
- スキーマ一覧を取得したとき、pg_ で始まるスキーマと information_schema は含まれない
- 接続中のカタログと異なるデータベース名でスキーマ一覧を取得したとき、IllegalArgumentException が発生する
- スキーマ一覧を取得した後にそのスキーマを削除しても、キャッシュ有効期間内は一覧に残る（キャッシュから返る）

### DatabaseDefinitionApiMediumTest（medium、MockMvc）

- GET /do/databases を呼んだとき、200 でデータベース一覧が返る
- GET /do/databases/{接続中のデータベース名} を呼んだとき、200 でスキーマ一覧が返る
- GET /do/databases/{存在しないデータベース名} を呼んだとき、エラーレスポンス（500 ProblemDetail）が返る

## 備考

- エラー時のステータスは現行実装の挙動（専用 ExceptionHandler が無く 500）をそのまま記録する。400 等への是正は本 Issue の範囲外とし、完了コメントで申し送る
- スキーマのコメントが3区切り以上（カナ;種別;説明）の場合、現行実装は SchemaInfo.description に2番目の要素だけを入れる。UC-02 の記述（";"以降が説明）との差異として完了コメントで申し送る
