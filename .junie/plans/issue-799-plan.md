# Issue #799 計画: UC-AS-ORG-011 組織階層を変更する

## 概要

組織の親（parentOrganizationId）を変更する専用操作が未実装。UC-AS-ORG-002 の更新（#795）では対象外とした RL-AS-ORG-06／07 を、この UC で実装する。

## ルール（条件一覧より）

- RL-AS-ORG-06（階層循環参照禁止）: 組織階層に循環参照がないこと
- RL-AS-ORG-07（親組織の有効性チェック）: 親組織は有効な組織であること。「有効」は #795 の決定（RL-AS-ORG-08）と揃え、status が INACTIVE の組織は有効でないとみなす

## 設計

- `Organization.changeParent(@Nullable SnowflakeId)` を追加（親の付け替え。null はルート化）
- `OrganizationCommand.changeParent(organizationId, newParentOrganizationId)` を追加
  - 対象が存在しない: EntityNotFoundException
  - 対象が INACTIVE: IllegalStateException（#795 の RL-AS-ORG-08 と同じ扱い）
  - 新しい親が存在しない: EntityNotFoundException（RL-AS-ORG-07）
  - 新しい親が INACTIVE: IllegalStateException（RL-AS-ORG-07）
  - 循環: 新しい親が対象自身、または新しい親の祖先チェーンに対象が含まれる場合は IllegalStateException（RL-AS-ORG-06）
- API: PATCH /api/organizations/{id}/parent、ボディは `{"parentOrganizationId": <数値|null>}` → 204
- OrganizationHierarchy エンティティ（party ベース）は既存コードで未使用のため対象外。階層の正は Organization.parentOrganizationId とする

## テスト

- Small: OrganizationCommandImplTest に changeParent のケースを追加（正常、対象なし、親なし、親INACTIVE、自己親、子孫への付け替えで循環、INACTIVE対象、null でルート化）、OrganizationCommandApiTest に PATCH のケースを追加
- Medium: OrganizationCommandMediumTest に階層変更の永続化と循環・無効な親の拒否を追加

## 検証

- 対象テスト（Small／Medium）、backend Small 全体

## 結果

（検証後に追記）

## 結果

- Small（対象）: OrganizationCommandImplTest に changeParent 8件、OrganizationCommandApiTest に PATCH 2件を追加し成功
- Medium: OrganizationCommandMediumTest に3件追加し成功
- backend Small 全体: 2804件・失敗0・スキップ1（#798 着地時点の2794件から +10件）
- 実績: 約1.6時間（見込み約1.5時間）
- 検証中に判明: JPA 読み込み時、NULL の parentOrganizationId は Java null ではなく SnowflakeId.EMPTY で返る（SnowflakeIdConverter が reconstruct を使うため）。祖先チェーンの終端判定は null と EMPTY の両方に対応した
