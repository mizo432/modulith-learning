# Issue #802 UC-AS-PARTY-001 パーティーを登録する 実装計画

## 前提調査（2026-12-05 実測）

- UC-AS-PARTY-001「新しい実体(Party)を登録する」。関連ルール: RL-AS-PARTY-01 パーティーID一意性、RL-AS-PARTY-02 必須項目入力チェック、RL-AS-PARTY-03 有効期間の整合性（validFrom ≤ validTo）
- `Party` は抽象エンティティ（TABLE_PER_CLASS）。具体型は Person / Org / OrgUnit で、Party 自体は生成できない
- 法人（Org）の登録は実装済み: `CreateOrgCommand#create(OrgDto)` と `CreateOrgCommandService`（必須チェック、親組織の存在確認、Org.create、保存）。Medium テストもある
- 個人（Person）の登録は未実装: `CreatePersonCommand` はメソッドの無いマーカーインターフェース、`CreatePersonCommandService` は空のスタブ。`Person.create(partyId, partyTypeCode, code, validFrom, legalName, dateOfBirth, dateOfDie)` ファクトリは存在する
- party モジュールに REST API は無い（Org 登録もコマンド層まで）。画面 SCR-AS-PARTY-002 のメール・電話・メモは Person エンティティに項目が無い

## スコープ決定（モジュール内の既存設計に倣う）

- 本 Issue では未実装の個人（Person）登録を、法人（Org）登録の既存実装に倣って実装する。Org 登録は実装済みのため対象外
- REST API は party モジュールに前例が無いため設けない
- 画面のメール・電話・メモはエンティティに項目が無いため対象外（#797 の前例と同様、画面とエンティティの差異として記録する）

## 実装

- `spi/party/person/dto/PersonDto` を新設する（code、legalName、dateOfBirth、dateOfDie（null 可））。dto パッケージには @NullMarked の package-info を置く（org/dto の前例）
- `spi/party/CreatePersonCommand` に `void create(PersonDto)` を追加する
- `party/command/CreatePersonCommandService` を実装する: DTO が null なら IllegalArgumentException。legalName（null または空）、code（null または空）、dateOfBirth（null）を必須チェックし IllegalArgumentException（RL-AS-PARTY-02）。partyTypeCode は PERSON 固定、validFrom は Clock の現在時刻（Org の前例）。validTo は設定しないため RL-AS-PARTY-03 は自明に満たす。partyId は SnowflakeIdGenerator で採番する（RL-AS-PARTY-01）

## テスト

- Small: CreatePersonCommandServiceTest（モック。正常系で保存される Person の項目を検証、必須項目の欠落で例外）
- Medium: CreatePersonCommandServiceMediumTest（CreateOrgCommandServiceMediumTest の前例。保存と必須チェック）
- backend Small 全体で回帰を確認する

## 結果

- Small（対象）: CreatePersonCommandServiceTest 5件が成功
- Medium: CreatePersonCommandServiceMediumTest 3件が成功
- backend Small 全体: 2817件・失敗0・スキップ1（#801 着地時点の2812件から +5件）
- 初回の全体実行で PackageCycleTest が失敗した。CreatePersonCommand を spi.party に置くと spi.party → person.dto → person → spi.party の循環になるため、Org の前例（CreateOrgCommand は org.dto 内）に倣い CreatePersonCommand を spi.party.person.dto へ移して解消した
- 実績: 約1.3時間（見込み約1.5時間）
