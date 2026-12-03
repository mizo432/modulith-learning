# Issue #1143 計画: NullAway @NullMarked を generic に適用する

## 対象
- undecided/generic 配下の全パッケージ（156ファイル）
- #1112 の仮適用時の実測では NullAway エラー100件以上（javac の表示上限で打ち切り）。主な対象は addressReg の ChouAza、bankReg の Bank／Branch、largeRecordBatch の LargeRecord、calendarReg の Holiday、bankReg のバッチリーダー・プロセッサ群、accountMgmt の User

## 方針（Issue の対応方針どおり、#1142 の型を踏襲）
- マスタ系エンティティのフィールド null 可否をスキーマ（@Column の nullable）と突き合わせて @Nullable を付ける
- Spring Batch のリーダー・プロセッサはパラメータ・戻り値の null 契約（ItemReader／ItemProcessor の仕様）を確認して注釈を付ける
- JPA エンティティ等で初期化を静的に検証できない場合は、理由コメント付き @SuppressWarnings("NullAway") をクラス単位で付ける（#1112 の notification、#1142 の jobmanagement の前例）
- 振る舞いを変える修正が必要な場合は本 Issue で判断せず、ユーザーに相談する

## 手順
1. 全パッケージに @NullMarked の package-info を付ける（既存の package-info には注釈を追加）
2. :backend:compileJava で NullAway エラーを集め、ファイル単位で解消する（エラーが表示上限を超える場合は波状に解消する）
3. backend small テスト全体で検証する

## 受け入れ条件（Issue より）
- 対象範囲の全パッケージに @NullMarked（package-info）
- :backend:compileJava が NullAway エラーなしで通る
- backend small テスト全体がパスする

## 結果（2026-12-03）
- @NullMarked 適用（package-info 74件: 新規56・既存18へ注釈追加）で NullAway エラーが顕在化し、javac の表示上限（100件）を超える分を含め波状に全件を解消した（第1波101件、第2波56件、第3波1件）
- エンティティ（ChouAza／City／Prefecture／Bank／Branch／LargeRecord／Holiday／SampleItem／BankMasterImport／BranchMasterImport）: @Column の nullable と突き合わせ、nullable なフィールドへ @Nullable、初期化の静的検証ができない点は理由コメント付き @SuppressWarnings("NullAway") をクラスに付けた（#1112・#1142 の前例）
- CSV リーダー群（bankReg／addressReg／calendarReg／largeRecordBatch／sampleBatch）: open() で初期化するフィールド群を @Nullable にし、Super CSV の nameMapping は要素 null（列スキップ）を許すため要素型にも @Nullable を付けた。BankCsvItemReader の zipFile チェックは checkNotNull では NullAway に効かないため、同じ例外を投げる明示チェックに変えた
- プロセッサ・オペレーター: parseDate の引数（null でデフォルトを返す実装）、run の引数（null を処理する実装）、@Value 注入フィールド（フィールド単位の @SuppressWarnings）など、実装の null 契約に合わせて注釈を付けた
- accountMgmt の User: Lombok の @NoArgsConstructor を理由コメント付き @SuppressWarnings を付けた明示コンストラクタに置き換え、validTo を @Nullable にした。PasswordChangeDto の currentPassword（初回ログイン時は null）も @Nullable にした
- documentMgmt: DocumentResponse の null が入り得るフィールドを @Nullable にした。コントローラーはコマンドの @NonNull 契約に合わせて requireNonNull で受けた（従来も null はビルダーのチェックで NPE になる）。DeleteDocumentCommand の actorEmployeeId は SPI の delete が @Nullable を許す契約に合わせて @Nullable にし、サービス側に actor の null チェックを足した（null の操作者は従来は事実上到達不能で、到達した場合は権限なしとして扱うのが SPI の契約に沿う）
- 検証（実測）: :backend:compileJava が NullAway エラーなしで成功。backend small 2746件／失敗0／スキップ1
