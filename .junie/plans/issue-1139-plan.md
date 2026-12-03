# Issue #1139 対応計画

## 対象

relationshipMgmt の spi.party 親パッケージと子パッケージ（org／orgUnit／各 dto）間の循環6件を解消する（親 Issue #1111）。

## 調査結果（2026-12-03 実測）

親パッケージ（spi.party）から子パッケージへの参照は次の4クラスのみ（Party.java の org／OrgUnit への言及は Javadoc の {@link} のみで、バイトコード上の依存ではない）。

| クラス | 参照先 | 利用側 |
|---|---|---|
| OrgQuery | org.Org | party/query/OrganizationQueryService |
| OrgUnitQuery | orgUnit.OrgUnit | party/query/OrgUnitQueryService |
| CreateOrgCommand | org.dto.OrgDto | party/command/CreateOrgCommandService |
| CreateOrgUnitCommand | orgUnit.dto.OrgUnitDto | party/command/CreateOrgUnitCommandService |

子→親の参照（Org／OrgUnit が Party を継承し GovtAssignedId／SearchName／PartyTypeCode を使う）は維持する。orgUnit→org の参照も一方向のため維持する。

## 方針

- クエリはエンティティのパッケージへ移す（PersonQuery が spi.party.person にある前例に合わせる）
  - OrgQuery → spi.party.org
  - OrgUnitQuery → spi.party.orgUnit
- コマンドは引数の DTO と同じパッケージへ移す。エンティティのパッケージへ移すと org→org.dto の参照が生まれ、OrgDto の org 値オブジェクト参照と循環するため
  - CreateOrgCommand → spi.party.org.dto
  - CreateOrgUnitCommand → spi.party.orgUnit.dto
- 参照側（party/query、party/command の各サービスとテスト）の import を新しい FQN へ追随させる
- ArchitectureTest（PackageCycleTest）のスライス畳み込みを狭める。spi.party 配下で畳むのは #1140 の対象（bankAccount／contact／phoneNumber の各サブツリー）だけにし、personRole.spi.employee の畳み込みは #1140 のため残す

## 手順

1. ArchitectureTest の畳み込みを先に狭め、対象テストが失敗すること（循環6件の検出）を確認する（Red）
2. 4クラスを git mv で移動し、package 宣言と全参照を追随させる
3. ArchitectureTest が通過することを確認する（Green）
4. バックエンド small 全体と、関係する medium テスト（CreateOrgCommandServiceMediumTest 等）を実行する
5. push して PR を作成し、CI を確認する

## 検証基準

- ArchitectureTest が成功すること
- バックエンド small 全体が成功すること（ベースライン 2746 件・失敗 0・スキップ 1）

## 実施結果（2026-12-03）

- ArchitectureTest の畳み込みを bankAccount／contact／phoneNumber のサブツリーだけに狭めたところ、循環6件が検出され失敗することを確認した（Red。他のテストは全て成功）
- OrgQuery を spi.party.org へ、OrgUnitQuery を spi.party.orgUnit へ、CreateOrgCommand を spi.party.org.dto へ、CreateOrgUnitCommand を spi.party.orgUnit.dto へ移動し、参照側5ファイルの import を追随させた
- 検証（実測）：バックエンド small 全体 2746 件・失敗 0・スキップ 1（循環検査を含む）。medium は party パッケージ配下 26 件・失敗 0（CreateOrgCommandServiceMediumTest、OrganizationQueryServiceMediumTest を含む）
