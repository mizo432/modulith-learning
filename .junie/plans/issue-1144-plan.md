# Issue #1144 計画：NullAway @NullMarked を association（relationshipMgmt）に適用する

## 目的
#1112 で有効化した NullAway（JSpecify @NullMarked + Error Prone）の適用範囲を undecided/association（176ファイル、ほぼ relationshipMgmt）へ広げ、null 不整合をコンパイル時に検出できるようにする。

## 対象範囲
- `backend/src/main/java/undecided/association` 配下の全51パッケージ
  - 既存 package-info 38件へ @NullMarked を追加（Spring Modulith の @ApplicationModule／@NamedInterface は維持）
  - package-info の無い13パッケージへ新規作成
- 主な対象クラス：spi/party の値オブジェクト群（Address、LegalName、LastName／FirstName、Party ほか）、personRole／orgRole／partyRole の spi・internal

## 事前確認（#1143 の教訓に基づく）
- 対象範囲のリポジトリ11件を実読し、単一エンティティを返す derived finder が無いことを確認した。カスタム finder は DepartmentRepository.findByCode（Optional）、ContactUseRepository.findByPartyId（List）／findByPartyIdAndType（Optional）のみで、@NullMarked 適用で Spring Data の null 返却契約が変わる箇所はない（#1143 の City／Prefecture のような EmptyResultDataAccessException の再発経路なし）

## 進め方
1. 全パッケージへ @NullMarked（package-info）を付ける
2. `./gradlew :backend:compileJava` で NullAway エラーを洗い出す（javac の表示上限が約100件のため、解消するたびに再コンパイルして次を表示させる）
3. エラーの解消は既存の前例に従う
   - 値オブジェクトはコンストラクタ初期化が基本。Lombok の @NoArgsConstructor は明示的な protected コンストラクタ＋コンストラクタへの @SuppressWarnings("NullAway") へ置き換える（#1142 の前例）
   - JPA エンティティ等でコンストラクタ初期化を静的に検証できない場合は、理由コメント付きでクラス単位の @SuppressWarnings("NullAway")（#1112 の notification、#1142・#1143 の前例）
   - DB スキーマ上 null 許容のフィールド・引数・戻り値には @Nullable を付ける
   - 振る舞いを変える修正が必要な場合は、本 Issue 内で判断せずユーザーに相談する
4. backend small テスト全体で既存の振る舞いが変わっていないことを確認する

## 受け入れ条件
- 対象範囲の全パッケージに @NullMarked（package-info）がある
- `./gradlew :backend:compileJava` が NullAway エラーなしで通る
- backend small テスト全体がパスする

## 結果

- package-info: 50件（既存38件へ注釈追加、新規12件）。ただし personRole.spi.employee は対象外とした（下記「制約」参照）
- NullAway エラー解消の波: 第1波100件（javac 表示上限）→ 第2波71件 → 第3波5件 → 0件
- 対応の要点:
  - 値オブジェクト（StringCode 系・DateTimeValue 系）: 「空」インスタンスのセマンティクスのため value を @Nullable にし、コンバーターも @Nullable 契約にした。マスク付き toString はマスカが null を返すため、挙動を変えないようメソッド単位の @SuppressWarnings(NullAway) で対応
  - エンティティ28クラス: Lombok @NoArgsConstructor を理由コメント付き @SuppressWarnings(NullAway) の明示コンストラクタに置換。@Column の nullable と突き合わせて @Nullable を付与
  - Address: 本体・ゲッター・Builder・コンバーターへ @Nullable を伝播
  - ファクトリ引数・サービス: Role.create / RoleAssignmentForOrg.create / Employee.create の引数を呼び出し側に合わせて @Nullable 化。CreateOrgCommandService / CreateOrgUnitCommandService は DTO の code を Objects.requireNonNull で受けた
- 検証（実測）:
  - :backend:compileJava 成功（NullAway エラー 0件）
  - backend small: 2746件 / 失敗0 / スキップ1（ベースライン一致）
  - medium（undecided.association.*）: 51件 / 失敗0 / エラー0 / スキップ0

## 制約（personRole.spi.employee）

このパッケージの package-info に注釈を付けると package-info.class が生成され、Hibernate 7.4.15 が EntityManagerFactory 起動時にパッケージ名をクラスとして読み込もうとして ClassNotFoundException で失敗する（Spring ORM 7.1.0 の PersistenceManagedTypesScanner が package-info.class を管理対象パッケージとして渡す経路）。@NullMarked でも @NamedInterface でも再現し、注釈を外すと解消することを medium テストで実証した。他の49パッケージでは発生しない。恒久対応はサブ Issue で追跡する。
