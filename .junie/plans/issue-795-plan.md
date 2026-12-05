# Issue #795 UC-AS-ORG-002 組織を更新する 実装計画

## 概要

- 対象: UC-AS-ORG-002「組織を更新する」（AS-ORG-ROLE 組織ロール、アクター AC-AS-01 組織管理者）
- 現状: Organization は参照系（OrganizationApi の GET のみ）で更新系が未実装。Department には Command 系（DepartmentCommand／DepartmentCommandImpl／DepartmentCommandApi）があるが update はスタブ（return this）
- 範囲: バックエンドのみ（組織の画面・FE は存在しない。Department もバックエンドのみ）

## 決定事項

- RL-AS-ORG-08 の「廃止された組織」= status が INACTIVE の組織とし、更新不可とする（2026-12-05 ユーザー決定・案A。Issue コメントに記録、条件一覧にも反映）
- 本 UC に紐づく条件は RL-AS-ORG-05（有効開始日 ≤ 有効終了日）と RL-AS-ORG-08 のみ。階層循環（RL-AS-ORG-06）と親組織の有効性（RL-AS-ORG-07）は UC-AS-ORG-011 の担当のため対象外
- 更新可能項目: name／organizationTypeCode／parentOrganizationId／status／validFrom／validTo。organizationId／partyId／organizationCode は変更しない
- 例外: 対象なし=EntityNotFoundException（DepartmentCommandImpl の流儀）、INACTIVE の更新=IllegalStateException、有効期間の不整合=IllegalArgumentException（CreateOrgCommandService の流儀）

## 変更内容

1. `orgRole.spi.Organization` に `update(Organization)` を実装する（Department.update の形に倣い、実コピーを行う。RL-AS-ORG-05 の検証を含む）
2. `orgRole.internal.organization.OrganizationCommand`（新規）: `void update(SnowflakeId organizationId, Organization organization)`
3. `orgRole.internal.organization.OrganizationCommandImpl`（新規）: 取得→INACTIVE チェック（RL-AS-ORG-08）→ update → save
4. `orgRole.internal.organization.OrganizationCommandApi`（新規）: PUT /api/organizations/{id} → 204 No Content
5. RDRA 条件一覧（条件一覧.tsv）の RL-AS-ORG-08 の説明に INACTIVE の定義を追記する

## Tidy First

- Organization のコンストラクタに validTo が無い点は update 内のフィールドコピーで扱い、コンストラクタ自体は変更しない（影響範囲を絞る）
- Department.update のスタブは本 Issue の範囲外として触らない

## テスト（先行作成）

- Small: OrganizationTest（update のコピー、RL-05 違反、validTo null 可、開始=終了 可）
- Small: OrganizationCommandImplTest（正常更新、対象なし、INACTIVE で更新不可・保存しないこと）
- Small: OrganizationCommandApiTest（PUT で 204、コマンドへ委譲されること）
- Medium: OrganizationCommandMediumTest（実 DB で更新が永続化されること、INACTIVE 組織の更新が拒否されること）
- API のリクエストボディ（Organization エンティティ）の Jackson 結合は Medium で実測し、効かなければコンストラクタへ @JsonCreator／@JsonProperty を付ける

## 検証

- 対象テスト（Small／Medium）→ backend Small 全体

## 結果

- Small（対象）: OrganizationTest 4件、OrganizationCommandImplTest 3件、OrganizationCommandApiTest 1件、いずれも成功
- Medium: OrganizationCommandMediumTest 3件成功（永続化、INACTIVE の更新拒否、有効期間の不整合拒否）
- backend Small 全体: 2779件・失敗0・スキップ1（ベースライン2771件から +8件）
- API のエンティティ結合（Jackson）は Small の API テストで実測し、問題なし
- 実績: 約0.6時間（見込み約2時間。既存パターンの踏襲が効いた）
