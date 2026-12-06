# Issue #809 UC-AS-PERSON-007 所属組織を変更する 実装計画

## 概要

- 対象: UC-AS-PERSON-007「所属組織を変更する」（従業員の所属組織・部署を変更する。アクター AC-AS-01 組織管理者、BUC-AS-PERSON-03）
- UC の個別ファイルは無く、ユースケース一覧の定義が正本
- 関連する RDRA 成果物
  - 画面: SCR-AS-PERSON-004 所属変更（変更後_組織 必須、変更後_部署 任意、有効期間_開始日 必須、変更理由 任意。制約「開始日は過去の日付にできない」「所属変更は一貫性を持って実行する」「変更前の所属情報を履歴として記録する」）
  - 条件一覧: RL-AS-PERSON-06 所属組織の有効性チェック（所属組織は有効な組織であること）
  - 情報一覧: INF-AS-PERSON-03 所属対応表（valid_from／valid_to を持つ）
  - ステート: 従業員の有効（ST-AS-PERSON-001）／無効（ST-AS-PERSON-002）。所属対応表にステートは定義されていない
- 範囲: バックエンドのみ。変更履歴の取得は UC-AS-PERSON-008（#810）の範囲のため扱わない

## 現状（実測）

- 所属の正は `spi/Affiliation`（affiliationId、employeeId、organizationId、position、isPrimary、validFrom、validTo）。生成用コンストラクタのみで、振る舞いを持たない
- `AffiliationRepository` は `findByOrganizationId` のみ。`AffiliationQuery`（#801）は orgRole の `OrganizationApi` から使われている
- orgRole → personRole（`AffiliationQuery`）の依存が既にあるため、personRole から `orgRole.spi.OrganizationQuery` を呼ぶとモジュール循環になる
- `Organization.status` は文字列（"INACTIVE" で廃止）。判定は `OrganizationCommandImpl` の文字列定数比較で行っている

## 決定事項（2026-12-06、coordinator 承認済み）

- Q1 所属変更の表し方: 現在の主所属（isPrimary=true かつ validFrom ≤ 現在 かつ validTo が null または現在より後）の validTo を新しい有効開始日で閉じ、新しい主所属レコード（新 Snowflake ID、isPrimary=true、validTo=null）を作成する。主所属が無ければ新規作成のみ。部署は organizationId として受ける。変更理由は保持しない。有効開始日が過去日（Clock の今日より前）ならエラー
- Q2 RL-AS-PERSON-06: 依存逆転。personRole.spi に `OrganizationAvailability`（`isActive(organizationId)`）ポートを定義し、orgRole.internal に `OrganizationQuery` を使う実装を置く。モジュール循環を作らない

## 設計

1. `spi/OrganizationAvailability`（interface）: `boolean isActive(SnowflakeId organizationId)`。組織が存在し、かつ廃止（INACTIVE）でない場合に true
2. orgRole `internal/organization/OrganizationAvailabilityImpl`（パッケージプライベート、@Service）: `OrganizationQuery.findById` で取得し `Organization.isActive()` で判定
3. `Affiliation` に振る舞いを追加
   - `static Affiliation startPrimary(affiliationId, employeeId, organizationId, @Nullable position, validFrom)`: validTo=null の主所属を生成
   - `boolean isEffectiveAt(LocalDateTime at)`: validFrom ≤ at かつ（validTo が null または at < validTo）
   - `void closeAt(LocalDateTime validTo)`: validTo が validFrom より前なら IllegalStateException（RL-AS-PERSON-04 有効期間の整合性）
4. `AffiliationRepository#findByEmployeeIdAndIsPrimaryTrue(employeeId)` を追加
5. `spi/employees/dto/ChangeAffiliationCommand`: `SnowflakeId change(SnowflakeId employeeId, SnowflakeId organizationId, @Nullable String position, LocalDate validFrom)`。新しい所属IDを返す
6. `internal/command/ChangeAffiliationCommandService`（@Transactional）
   - 有効開始日が `LocalDate.now(clock)` より前 → IllegalArgumentException
   - 従業員が無い → NotFoundBusinessException、従業員が無効（退社）→ IllegalStateException
   - 組織が有効でない → IllegalArgumentException（RL-AS-PERSON-06）
   - 現在の主所属を `closeAt(validFrom.atStartOfDay())` → 新しい主所属を `SnowflakeIdGenerator.nextIdValue()` で採番して保存
7. `internal/employee/EmployeeCommandApi` に `POST /api/employees/{employeeId}/affiliation-changes` を追加。リクエスト `{organizationId: string, position?: string, validFrom: "yyyy-MM-dd"}`、201 Created とレスポンス `{affiliationId: string}`（ID は string）
8. `EmployeeExceptionHandler` に IllegalArgumentException → 400 を追加（RFC 9457 ProblemDetail）

## Tidy First

- `Organization#isActive()` を追加し、`OrganizationCommandImpl` の文字列定数比較を置き換える（振る舞いは変えない）

## テスト（先行作成、AssertJ）

- Small: `OrganizationTest` に isActive（ACTIVE／INACTIVE）
- Small: `AffiliationTest`（startPrimary、isEffectiveAt の境界、closeAt の正常と validFrom より前の拒否）
- Small: `OrganizationAvailabilityImplTest`（有効／廃止／存在しない）
- Small: `ChangeAffiliationCommandServiceTest`（現在の主所属を閉じて新規作成、主所属なしで新規作成、過去日・従業員なし・退社済み・無効組織の拒否、終了済み主所属は閉じない）
- Small: `EmployeeCommandApiTest` に所属変更（201 と委譲、400・404・409 の Problem Details）
- Medium: `ChangeAffiliationCommandServiceMediumTest`（実 DB で旧所属の validTo と新所属が永続化される、無効組織は拒否され所属が変わらない）

## 検証

- 対象 Small → 対象 Medium → backend Small 全体（./gradlew :backend:test）

## 対象外

- 変更履歴の取得（#810）、変更理由の保持
- affiliation テーブルの Flyway マイグレーションと version 列（楽観ロック）は既存の未整備事項であり本 Issue では追加しない

## 結果

- Small（対象: personRole・orgRole 配下）: 158件成功。新規25件（AffiliationTest 7件、OrganizationAvailabilityImplTest 3件、ChangeAffiliationCommandServiceTest 8件、EmployeeCommandApiTest の所属変更 5件、OrganizationTest の isActive 2件）
- Medium: ChangeAffiliationCommandServiceMediumTest 2件成功。既存の AffiliationQueryMediumTest・InvalidateSimpleEmployeeCommandServiceMediumTest と合わせて計6件成功
- backend Small 全体: 2890件・失敗0・スキップ1（ModulithTest・ArchitectureTest を含む。依存逆転によりモジュール循環は発生していない）
