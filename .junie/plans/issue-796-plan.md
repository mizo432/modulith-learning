# Issue #796 UC-AS-ORG-003 組織を無効化する 実装計画

## 概要

- 対象: UC-AS-ORG-003「組織を無効化する」（組織・部署を廃止する。アクター AC-AS-01 組織管理者）
- 現状: #795 で OrganizationCommand 系（update）を新設済み。無効化は未実装
- 範囲: バックエンドのみ（#795 と同じ）

## 設計

- 無効化 = status を INACTIVE にすること（#795 で決定した RL-AS-ORG-08 の定義と対になる操作）。validTo は変更しない
- `Organization.deactivate()` を追加する
- `OrganizationCommand.deactivate(SnowflakeId)` を追加する。対象なし=EntityNotFoundException、既に INACTIVE=IllegalStateException（状態遷移の前条件。StoryMap の publish と同じ考え方）
- API は POST /api/organizations/{id}/deactivate → 204 No Content（StoryMap の POST /story-maps/{id}/publish と同じアクション形式）
- 本 UC に専用の RL は無い（条件一覧で UC-AS-ORG-003 を参照する条件は無し）。子組織の有無などは条件に無いため対象外

## テスト（先行作成）

- Small: OrganizationTest に deactivate の検証を追加、OrganizationCommandImplTest に deactivate の3件（正常／対象なし／既に INACTIVE）を追加、OrganizationCommandApiTest に POST の委譲・204 を追加
- Medium: OrganizationCommandMediumTest に永続化と既に INACTIVE の拒否を追加

## 検証

- 対象テスト（Small／Medium）→ backend Small 全体

## 結果

- Small（対象）: deactivate の5件（OrganizationTest 1件、ImplTest 3件、ApiTest 1件）成功
- Medium: OrganizationCommandMediumTest 5件成功（うち deactivate 2件を追加）
- backend Small 全体: 2784件・失敗0・スキップ1（#795 着地時点の2779件から +5件）
- 実績: 約0.6時間（見込み約1時間）
