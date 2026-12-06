# Issue #803 UC-AS-PARTY-002 パーティーを更新する 実装計画

## 対象

- UC-AS-PARTY-002「パーティーを更新する」: パーティーの基本情報を更新する
- 関連ルール: RL-AS-PARTY-03（有効期間の整合性）、RL-AS-PARTY-04（無効化後の更新制限）
- ベース: #802（UC-AS-PARTY-001 登録）の実装構造

## 調査結果

- party モジュールに REST API は無い。登録もコマンドサービスのみ（#802 のスコープ決定を踏襲し、本 Issue もサービス層のみとする）
- `Person` には `update(legalName, dateOfBirth, dateOfDie)` が既にある。`Org` には update メソッドが無い
- 画面 SCR-AS-PARTY-002 の項目（メールアドレス・電話番号・メモ）はエンティティに対応フィールドが無く、#802 と同様に対象外とする
- 詳細設計書の API 例（PUT /api/as/v1/parties/{partyId}、name/code）はエンティティモデルと一致しないため採用しない

## スコープ決定（モジュール前例に基づく）

- 法人・個人の両方を更新対象とする（登録が両方を対象とするため）
  - `UpdatePersonCommand`（spi/party/person/dto）+ `UpdatePersonCommandService`（party/command）
  - `UpdateOrgCommand`（spi/party/org/dto）+ `UpdateOrgCommandService`（party/command）
  - `Org.update(...)` を新設する（Person.update の前例に倣う）
- 更新対象フィールド
  - Person: legalName、dateOfBirth、dateOfDie（Person.update の範囲）。code は登録時の識別子として更新対象外
  - Org: orgName、orgCode、orgTypeCode、parentOrgId。status は更新対象外（状態変更は UC-AS-PARTY-003 #804 の無効化で行う。orgRole の #795/#796 の分離と同じ）
  - Org の orgCode を変更する場合は Party.code も同期する（登録時に code = orgCode の値で設定する不変条件を維持するため）
- RL-AS-PARTY-04（無効化後の更新制限）: Org は status が INACTIVE の場合に IllegalStateException で拒否する。Person には状態フィールドが無いため本 Issue では対象外（無効化の状態表現は #804 で導入される）
- RL-AS-PARTY-03（有効期間の整合性）: 更新対象に有効期間（validFrom/validTo）が含まれないため対象外
- 対象パーティーが存在しない場合は IllegalArgumentException（party モジュールの登録サービスの前例。当初 #808 の NotFoundBusinessException を想定したが、relationshipMgmt モジュールの allowedDependencies に exception モジュールが含まれず Spring Modulith 検証に違反するため、検証で判明して方針を変更した）
- 親組織の扱いは登録の前例に倣う: parentOrgId が null でない場合は存在を確認し、存在しなければ IllegalArgumentException。自分自身を親に指定した場合も IllegalArgumentException
- 必須チェックは登録サービスの前例に倣う（DTO が null、更新対象の必須フィールドが未設定の場合は IllegalArgumentException）
- イベント発行（EVT-AS-PARTY-002）は対象外（登録も発行していないモジュール前例）

## Tidy First（実装前の整理）

変更対象周辺の import 順の乱れを整える（振る舞いは変えない）

1. `spi/party/org/Org.java`: com.github の import と java.time の import の位置を整える
2. `spi/party/person/Person.java`: com.github の import と java.time の import の位置を整える
3. `party/command/CreateOrgCommandService.java`: import の順序と重複した空行を整える

## テスト計画（TDD）

- Small（Mockito 単体テスト）
  - `UpdatePersonCommandServiceTest`: 正常系（更新が保存される）、DTO null、legalName null、dateOfBirth null、対象が存在しない場合
  - `UpdateOrgCommandServiceTest`: 正常系（更新と code 同期）、DTO null、orgName 未設定、対象が存在しない場合、INACTIVE の組織（RL-AS-PARTY-04）、親組織が存在しない場合、自分自身を親にした場合
  - `OrgTest` に update メソッドのテストを追加、`PersonTest` に update メソッドのテストを追加
- Medium（Spring Boot + Testcontainers）
  - `UpdatePersonCommandServiceMediumTest`: 登録済み Person を更新して DB に反映されること、対象が存在しない場合
  - `UpdateOrgCommandServiceMediumTest`: 登録済み Org を更新して DB に反映されること、INACTIVE の組織が拒否されること、対象が存在しない場合

## 検証

- 対象テスト（small / medium）を実行する
- backend small 全体を実行する（ベースライン 2827 件・失敗 0）
