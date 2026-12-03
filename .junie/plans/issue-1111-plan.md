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

## 実施結果（2026-12-03）
- 検査追加: ArchitectureTest に PackageCycleTest（パッケージ単位のスライス循環検査）を追加した。ArchUnit 1.5.1 とテスト基盤（main 出力のテストクラスパス追加）は既存だったため、追加はこの検査のみ。
- 既存違反の確定: パッケージ import グラフの強連結成分（SCC）分析で、循環範囲は5件に確定した（全て relationshipMgmt 配下）。
  - spi.party 本体＋org／orgUnit／各 dto の親子循環 → #1139
  - spi.party.bankAccount／contact／phoneNumber の各 dto 循環と personRole.spi.employee／employee.dto の循環 → #1140
- 暫定措置: 上記2範囲（spi.party 配下、personRole.spi.employee 配下）は SliceAssignment で1スライスに畳む。範囲外のパッケージとの循環は引き続き検出する。#1139・#1140 の解消後に畳みを外す。
- 検証: backend small 全体 2743件／失敗0／スキップ1（PackageCycleTest 通過）。意図的循環（一時クラス undecided.cyclecheck.a／b、検証後に削除）では PackageCycleTest が失敗することを確認した。
