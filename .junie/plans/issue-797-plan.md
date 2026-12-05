# Issue #797 UC-AS-ORG-005 店舗を登録する 実装計画

## 概要

- 対象: UC-AS-ORG-005「店舗を登録する」（新しい店舗を登録する。アクター AC-AS-01 組織管理者）
- 現状: Store エンティティ（orgRole.spi）のみ存在し、Repository／Command／API は未実装。情報は INF-AS-ORG-05 店舗
- 範囲: バックエンドのみ（#795／#796 と同じ）

## 条件と決定

- RL-AS-ORG-03（店舗コード一意性）: 店舗コードはエンティティにも登録画面（SCR-AS-ORG-007）にも項目が無い。ユーザー決定（2026-12-05、A案）により、会社内での店舗名の一意として実装する。条件一覧の RL-AS-ORG-03 に読み替えの注記を入れる
- RL-AS-ORG-04（必須項目入力チェック）: エンティティの非null項目（name／companyId／status／validFrom）が未入力なら IllegalArgumentException（CreateOrgCommandService の流儀）
- 所属会社（companyId）の組織が存在しない場合は EntityNotFoundException
- 会社内で同じ店舗名が既にある場合は IllegalStateException
- 店舗タイプ／メモは画面にあるがエンティティに項目が無いため対象外（エンティティを正とする。#795 の SCR の扱いと同じ）

## 設計

- `internal/store/` に StoreRepository／StoreCommand／StoreCommandImpl／StoreCommandApi を新設する（Department／Organization の Command 系と同じ構成）
- StoreRepository は CrudRepository<Store, SnowflakeId> に existsByCompanyIdAndName を追加する
- API は POST /api/stores → 201 Created、Location に /api/stores/{storeId}（Department の POST と同じ形式）

## テスト（先行作成）

- Small: StoreCommandImplTest（正常／必須未入力／会社なし／会社内で名前重複）、StoreCommandApiTest（POST の委譲・201・Location）
- Medium: StoreCommandMediumTest（永続化、会社内で名前重複の拒否、別会社では同名可、存在しない会社の拒否）

## 検証

- 対象テスト（Small／Medium）→ backend Small 全体

## 結果

- Small（対象）: StoreCommandImplTest 4件、StoreCommandApiTest 1件成功
- Medium: StoreCommandMediumTest 4件成功
- backend Small 全体: 2789件・失敗0・スキップ1（#796 着地時点の2784件から +5件）
- 実績: 約1.2時間（見込み約1.5時間。RL-AS-ORG-03 の決定確認を含む）
