# Issue #1140 計画: dto パッケージ循環（4件）の解消

## 対象（ArchitectureTest の畳み込みで凍結中の循環）
1. spi.party.bankAccount ↔ spi.party.bankAccount.dto
2. spi.party.contact ↔ spi.party.contact.dto
3. spi.party.phoneNumber ↔ spi.party.phoneNumber.dto
4. personRole.spi.employee ↔ personRole.spi.employee.dto

## 調査結果（2026-12-03 実測）
- エンティティ側 → dto 側の参照は、いずれも DTO を引数に取るコマンドインタフェースからのみ:
  - bankAccount: CreateBankAccountCommand（→BankAccountDto）、CreateBankAccountUseCommand（→CreateBankAccountUseDto）、UseBankAccountCommand（→BankAccountUseDto）
  - contact: CreateContactUseCommand（→CreateContactUseDto）
  - phoneNumber: CreatePhoneNumberCommand（→PhoneNumberDto）
  - employee: CreateSimpleEmployeeCommand／UpdateSimpleEmployeeCommand（→EmployeeDto）
- dto 側 → エンティティ側の参照は DTO が値オブジェクト（AccountNumber 等）や Person を参照するもので、一方向にできる
- #1139 と同型: コマンドを dto パッケージへ移すとエンティティ側の参照が消え、一方向になる

## 手順
1. ArchitectureTest の畳み込み（bankAccount／contact／phoneNumber／employee の subtree）を外し、Red（循環4件の違反）を確認する
2. コマンド7ファイルを各 dto パッケージへ移動し、package 宣言と import を直す（DTO の import は同一パッケージ化で削除）
3. 参照側（party/command のサービス5件、personRole のサービス、テスト）の import を新 FQN へ置換する
4. 検証: backend small 全件＋関係パッケージの medium テスト

## 受け入れ条件（Issue より）
- 4件の循環が解消される
- PackageCycleTest の畳み込み（bankAccount／contact／phoneNumber／employee 分）が不要になる
- 全テストが通る

## 結果（2026-12-03）
- Red: 畳み込みを外すと PackageCycleTest が失敗し、循環3件（bankAccount／contact／phoneNumber）を検出した。employee の循環はこの時点では表面化しなかったが、party 側3件を解消すると検出された（ArchUnit の循環検出が大きな連結成分の中で隠していたもの）
- 解消: コマンド7ファイルを各 dto パッケージへ移動（bankAccount 3件、contact 1件、phoneNumber 1件、employee 2件）。参照側のサービス7ファイルの import を更新
- 検証（実測）: backend small 2746件／失敗0／スキップ1（PackageCycleTest は畳み込みなしで成功）。medium（relationshipMgmt 配下）51件／失敗0
