# Issue #804 UC-AS-PARTY-003 パーティーを無効化する 実装計画

## 対象

- UC-AS-PARTY-003「パーティーを無効化する」: パーティーを無効化する
- 状態遷移: Active（ST-AS-PARTY-001）→ Inactive（ST-AS-PARTY-002）。トリガーは TR-AS-PARTY-02
- UC-003 自体に紐づく RL ルールは無い。RL-AS-PARTY-04（無効化後の更新制限）は UC-002 側のルールで、本 Issue で Person 分が判定可能になる
- ベース: #802（登録）・#803（更新）の実装構造

## 調査結果

- party モジュールに REST API は無い（#802・#803 と同じくサービス層のみ）
- Party 基底クラスに状態フィールドは無い。サブクラスでは Org が OrgStatus、OrgUnit が OrgUnitStatus を持ち、Person だけ状態が無い
- OrgUnit は登録（CreateOrgUnitCommandService）が未実装のため、#802・#803 の範囲判断と同じく対象外とする
- party のコマンドサービスは Clock をコンストラクタ注入して現在時刻を得ている（CreatePersonCommandService の前例）

## 設計判断（2026-12-06、ユーザー決定。Issue コメントで記録済み）

- 無効化の表し方（B案）
  - Org: 既存の状態（OrgStatus）を INACTIVE にする
  - Person: 状態カラムは追加せず、Party の有効終了日（validTo）に現在日時を設定する。validTo が設定済みで現在日時以前であれば無効化済みとして扱う
- 既に無効化されている対象の再無効化は IllegalStateException（#808 の従業員無効化と同じ）
- 対象が存在しない場合は IllegalArgumentException（party モジュールの前例。relationshipMgmt の allowedDependencies に exception モジュールが含まれないため NotFoundBusinessException は使えない。#803 で確認済み）

## スコープ

- `Org.deactivate()` を新設する（status を INACTIVE にする）
- `InvalidateOrgCommand`（spi/party/org/dto）+ `InvalidateOrgCommandService`（party/command）
- `Person.invalidate(LocalDateTime)` を新設する（validTo に無効化日時を設定する）
- `InvalidatePersonCommand`（spi/party/person/dto）+ `InvalidatePersonCommandService`（party/command、Clock 注入）
- RL-AS-PARTY-04 の Person 分を有効化する: UpdatePersonCommandService が、無効化済み（validTo が現在日時以前）の Person の更新を IllegalStateException で拒否する（#803 の計画で「無効化の状態表現は #804 で導入される」として残した分）。UpdatePersonCommandService に Clock を追加する
- イベント発行は対象外（登録・更新も発行していないモジュール前例）

## Tidy First（実装前の整理）

- Org.java・Person.java の import 順は #803 の整理で整っており追加の整理は不要。新規ファイルは既存ファイルの並びに合わせる
- UpdatePersonCommandService への Clock 追加に合わせ、javadoc の例外説明を実態に合わせる（振る舞いの変更は本編の実装ステップで行う）

## テスト計画（TDD）

- Small（Mockito 単体テスト、アサーションは AssertJ）
  - `InvalidateOrgCommandServiceTest`: 正常系（INACTIVE になって保存される）、partyId が null、対象が存在しない場合、既に INACTIVE の場合
  - `InvalidatePersonCommandServiceTest`: 正常系（validTo に固定した現在日時が設定される）、partyId が null、対象が存在しない場合、無効化済みの場合
  - `UpdatePersonCommandServiceTest` に無効化済み Person の更新拒否（RL-AS-PARTY-04）を追加する
- Medium（Spring Boot + Testcontainers）
  - `InvalidateOrgCommandServiceMediumTest`: 登録済み Org を無効化して DB に反映されること、対象が存在しない場合
  - `InvalidatePersonCommandServiceMediumTest`: 登録済み Person を無効化して DB に反映されること、対象が存在しない場合

## 検証

- 対象テスト（small / medium）を実行する
- backend small 全体を実行する（ベースライン 2845 件・失敗 0）
