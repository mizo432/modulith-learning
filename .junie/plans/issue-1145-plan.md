# Issue #1145 計画: NullAway @NullMarked を agiloom に適用する

## 対象
- `backend/src/main/java/undecided/agiloom` 配下 432 ファイル、27 パッケージ
- モジュール: outcomeAdaptation / priorityDecision / productDiscovery / qualityVerification / requirementBacklog / sprintExecution
- #1112 の仮適用時実測: NullAway エラー 100 件以上（表示上限で打ち切り）、43 ファイル以上

## 事前確認（#1143・#1144 の教訓）
- 単一エンティティ finder の null 許容性: リポジトリ 35 ファイルのカスタム finder は全て Optional／List／boolean／void 返却で、bare finder は無し（#1143 型の EmptyResultDataAccessException のリスクなし）
- package-info.class と Hibernate の制約（#1144）: 適用後に agiloom の medium テストでスモーク確認する。発生した場合は当該パッケージを対象外とし、サブ Issue で追跡する

## 方針
- 全 27 パッケージへ package-info の @NullMarked を付ける（既存 19 件へ追加、新規 8 件を作成）
- エンティティのフィールド null 可否は Flyway スキーマ／@Column と突き合わせて決める
- JPA エンティティでコンストラクタ初期化を静的に検証できない場合は、理由コメント付きの @SuppressWarnings("NullAway") を検討する（#1112 notification の前例）
- 振る舞いを変える修正が必要な場合は本 Issue で判断せず、親 Issue（#1112）に相談する

## 手順
1. package-info へ @NullMarked を適用し、コンパイルして NullAway エラーを波状に解消する（javac の表示上限 100 件のため再コンパイルで残りを出す）
2. backend small テスト全件で検証する
3. agiloom の medium テストでスモーク確認する（package-info.class の Hibernate 制約の有無）
4. 結果を本ドキュメントに追記し、PR を作成する

## 受け入れ条件
- 対象範囲の全パッケージに @NullMarked（package-info）を付ける
- `./gradlew :backend:compileJava` が NullAway エラーなしで通る
- backend small テスト全体がパスする（既存の振る舞いを変えない）
