# Issue #849 UC-DIS-014 ステークホルダーを登録する 実装計画

## 対象

- UC-DIS-014「ステークホルダーを登録する」（RDRA: AG-01 プロダクトディスカバリー）
- 作成対象は INF-DIS-06 ステークホルダー。登録後に EVT-DIS-010「ステークホルダーが登録された」を発行する
- 入力は名前・関心事・影響範囲・連絡方法（UC 基本フロー 3）。必須項目の未入力はエラー（代替フロー 3a）

## 調査結果（2026-12-08）

- productDiscovery にステークホルダーの集約は存在しない（新規集約）。ScrumTeam の stakeholderEmployeeIds（従業員 ID の参照）は別概念で、今回は触れない
- RDRA 資料間の食い違い:
  - 連絡方法の必須性: UC 制約 1 は必須／項目辞書 2.9・INF-DIS-06/09・物理データモデルは任意
  - 関心事の最大長: 項目辞書・物理データモデルは 200／UC 制約 2・EVT-DIS-010 は 1000
  - 名前の最大長: 項目辞書 100／EVT-DIS-010 500。組織: 項目辞書 100／EVT-DIS-010 200。組織は UC 入力に無いが INF・項目辞書・SCR-003 にある
  - 影響範囲・連絡方法: 項目辞書はカテゴリー（CS-CODE、VARCHAR(50)、値は DB 保持 ADR-004、初期値集合は要確認）／SCR-003 ダミーは「全体」「メール」の自由記述、EVT-DIS-010 は影響範囲 1000・連絡方法 200。カテゴリーマスタのテーブルは未存在
  - 状態: 03.情報属性 INF-DIS-06 は 登録済み／参加中／不参加、01.情報 INF-DIS-09 は状態なし、項目辞書・物理データモデルに status 列なし
  - 要望との 1 対多関連（INF-DIS-06）は物理データモデルに無い

## 設計判断（コーディネーター承認済み 2026-12-08）

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | 連絡方法は必須。DB も NOT NULL | 必須性は UC（正）の制約 1（#848 と同じ方針） |
| 2 | 関心事は任意・最大 200 文字 | 項目辞書 2.9（桁数は項目辞書が正） |
| 3 | 名前は必須・最大 100 文字、組織は任意・最大 100 文字（任意入力として含める） | 項目辞書 2.9 |
| 4 | 影響範囲（任意）・連絡方法（必須）はカテゴリーコードとして保持し、アプリ側で CS-CODE 形式（`^[A-Z_]+$`）と最大 50 文字を検証する。カテゴリーマスタ・初期値集合・存在チェックは本 Issue 対象外 | 項目辞書 2.9・ADR-004。値集合が未確定のため |
| 5 | 状態は持たない | 項目辞書・物理データモデル |
| 6 | テーブルは undecided_ag.stakeholders（id, name, organization, interest, impact_scope, contact_method, registered_at, updated_at）。version 列なし。要望との関連は持たない | 物理データモデル・項目辞書（登録日時は registered_at）。テーブル名の複数形と version 列なしは先例 Issue／Request に倣う |
| 7 | イベント StakeholderRegistered(stakeholderId, name, organization, interest, impactScope, contactMethod, occurredAt)。API は POST /api/v1/stakeholders → 200 + StakeholderResponse、IAE→400（RFC 9457） | #1〜#6 と整合させる。先例 #848 |

- 任意項目の空文字・空白のみは null に正規化する（#848 と同じ）
- 長さ制約・コード形式は Stakeholder の定数（NAME_MAX_LENGTH=100、ORGANIZATION_MAX_LENGTH=100、INTEREST_MAX_LENGTH=200、CATEGORY_CODE_MAX_LENGTH=50、CATEGORY_CODE_PATTERN）を単一の情報源とする（ADR-002）
- 参照系は対象外。コマンドコントローラが登録結果を返すため StakeholderQueryService#findById のみ用意する
- フロントエンドは対象外
- 項目辞書・物理データモデルへの反映（連絡方法の必須化、テーブル名）は本 Issue では行わず、別途の資料更新で追随させる

## Tidy First

- 新規集約の追加で既存コードの変更は不要。#848 で CommandPreconditions（checkMaxLength／blankToNull）が抽出済みのため、整理対象はない。refactor コミットは作らない

## 実装内容

- spi: Stakeholder、StakeholderRegistered
- internal: StakeholderRepository、command/RegisterStakeholderCommand・RegisterStakeholderCommandService、query/StakeholderQueryService、presentation/RegisterStakeholderRequest・StakeholderResponse・StakeholderResponseConverter・StakeholderCommandController・StakeholderExceptionHandler（IAE→400、RFC 9457）
- Flyway: ag/V20261208170000__add_stakeholders_table.sql

## テスト（TDD、AssertJ）

- small: RegisterStakeholderCommandServiceTest（全項目保存・任意項目省略／空白→null・イベント発行・名前必須・連絡方法必須・名前 100／組織 100／関心事 200／影響範囲・連絡方法 50 文字境界・コード形式違反）
- medium: StakeholderMediumTest（保存と参照、イベント発行）、StakeholderCommandEndpointMediumTest（POST 200・必須欠落 400・桁超過 400・コード形式違反 400 Problem Details）

## 検証

- 対象 small／medium、backend small 全体。マイグレーションは Testcontainers の PostgreSQL に適用して確認
