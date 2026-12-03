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
