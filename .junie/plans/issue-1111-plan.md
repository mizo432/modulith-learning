# Issue #1111 実装計画: ArchUnit を導入しパッケージ単位の循環参照を検査する

## 前提（調査で判明した現状）
- ArchUnit 1.5.1 は依存追加済み（backend/build.gradle.kts: archunitVersion=1.5.1、implementation の archunit と testImplementation の archunit-junit5）。tasks.test には main 出力を classpath へ追加する設定も入っている
- ArchUnit のテスト基盤も既にある（backend/src/test/java/undecided/ArchitectureTest.java。Entity／Repository／Service／Controller の配置、CQRS、ResponseEntity のルール。クラス全体に @Tag("small")）
- 不足しているのは「パッケージ循環参照」のルールだけ。本 Issue の作業はこのルールの追加と検証に絞る
- モジュール間の循環は Spring Modulith の ModulithTest.verifyPackageConformity が担保済み。本ルールはパッケージ単位を補う

## 設計方針
- 既存の ArchitectureTest に PackageCycleTest（@AnalyzeClasses packages="undecided"、DoNotIncludeTests）を追加する
- スライスは各クラスの所属パッケージそのものとし（SliceAssignment で packageName を識別子にする）、beFreeOfCycles でパッケージ間の循環を禁止する
- 既存違反が出た場合は、まず件数と場所を実測する。恒常的な解消が本 Issue の範囲を超える場合は、対象を切り分けて方針を Issue に記録する（ルール自体は弱めない）

## テストリスト（受け入れ条件の確認）
- パッケージ循環がないとき、循環検査テストが通過すること
- 意図的に循環する2パッケージ（main ソースに一時クラス）を追加したとき、循環検査テストが失敗すること（検証後に一時クラスは削除する）
- 既存の ArchitectureTest の他ルールと ModulithTest が引き続き通過すること
- Backend small 全体が通過すること

## Tidy First
- 変更は ArchitectureTest への追加のみ。新規ファイル・既存ファイルの整理は不要

## 見込み
- 着手 2026-12-03 11:18、見込み約2時間（〜13:20）。依存追加が済んでいるため、残りはルール追加と既存違反の実測・切り分けが中心
