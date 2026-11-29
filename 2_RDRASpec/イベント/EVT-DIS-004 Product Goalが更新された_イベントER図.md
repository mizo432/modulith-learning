# イベントER図

Product Goalが更新されたイベントで参照・更新する情報（エンティティ）間の関係を示すER図です。

## 1. 目的

本書は、AG-01 プロダクトディスカバリー業務領域のEVT-DIS-004 Product Goalが更新されたイベントで扱う情報（エンティティ）間の関係を示すER図（エンティティ関係図）です。

イベントが参照・更新する情報に焦点を当て、イベントのデータ構造を視覚的に明確にします。

## 2. イベント概要

| 項目             | 内容 |
|------------------|------|
| イベントID       | EVT-DIS-004 |
| イベント名       | Product Goalが更新された |
| 説明             | 既存のProduct Goalの期間・状態・指標が修正された |
| 関連ユースケース | UC-DIS-005 |
| 発生元           | 手動（UC-DIS-005 の操作） |

## 3. PlantUML ER図（英語版）

```plantuml
@startuml
title EVT-DIS-004 Event ER Diagram

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

entity "PRODUCT_GOAL" as PRODUCT_GOAL {
  * product_goal_ID : VARCHAR <<not null>>
  product_vision_ID : VARCHAR <<not null>>
  title : VARCHAR
  description : VARCHAR
  start_date : VARCHAR
  end_date : VARCHAR
  state : VARCHAR
  created_at : VARCHAR
  updated_at : VARCHAR
}

entity "PRODUCT_VISION" as PRODUCT_VISION {
  * product_vision_ID : VARCHAR <<not null>>
  title : VARCHAR
  target : VARCHAR
  problem : VARCHAR
  future_vision : VARCHAR
  description : VARCHAR
  state : VARCHAR
  created_at : VARCHAR
  updated_at : VARCHAR
}

entity "SUCCESS_METRIC" as SUCCESS_METRIC {
  * success_metric_ID : VARCHAR <<not null>>
  product_goal_ID : VARCHAR <<not null>>
  name : VARCHAR
  unit : VARCHAR
  baseline : DOUBLE
  target_value : DOUBLE
  data_source : VARCHAR
  update_frequency : VARCHAR
  created_at : VARCHAR
}

PRODUCT_VISION ||--o{ PRODUCT_GOAL : has
PRODUCT_GOAL ||--o{ SUCCESS_METRIC : has
@enduml
```

## 4. 日本語版 ER図

```plantuml
@startuml
title Product Goalが更新された イベントER図（日本語版）

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

entity "プロダクトゴール" as PRODUCT_GOAL {
  * プロダクトゴールID : VARCHAR <<not null>>
  関連ビジョンID : VARCHAR <<not null>>
  タイトル : VARCHAR
  説明 : VARCHAR
  開始日 : VARCHAR
  終了日 : VARCHAR
  状態(ゴール状態) : VARCHAR
  作成日 : VARCHAR
  更新日 : VARCHAR
}

entity "プロダクトビジョン" as PRODUCT_VISION {
  * プロダクトビジョンID : VARCHAR <<not null>>
  タイトル : VARCHAR
  対象者 : VARCHAR
  課題 : VARCHAR
  将来像 : VARCHAR
  説明 : VARCHAR
  状態 : VARCHAR
  作成日 : VARCHAR
  更新日 : VARCHAR
}

entity "成功指標" as SUCCESS_METRIC {
  * 成功指標ID : VARCHAR <<not null>>
  関連ゴールID : VARCHAR <<not null>>
  名前 : VARCHAR
  単位 : VARCHAR
  基準値 : DOUBLE
  目標値 : DOUBLE
  データ元 : VARCHAR
  更新頻度 : VARCHAR
  作成日 : VARCHAR
}

PRODUCT_VISION ||--o{ PRODUCT_GOAL : 持つ
PRODUCT_GOAL ||--o{ SUCCESS_METRIC : 持つ
@enduml
```

## 5. イベントが参照・更新する情報一覧

| 情報ID    | 情報名 | 英語名          | 操作種類 | 説明 |
|-----------|--------|-----------------|----------|------|
| INF-DIS-02 | Product Goal | PRODUCT_GOAL | 更新 | プロダクト目標、期間、状態 |
| INF-DIS-01 | Product Vision | PRODUCT_VISION | 参照 | プロダクトの対象者、課題、目指す将来像 |
| INF-DIS-09 | 成功指標 | SUCCESS_METRIC | 参照 | 指標の定義、基準値、目標値 |

## 6. 情報（エンティティ）一覧

| 情報ID    | 情報名 | 英語名          | 説明 | 情報種類 |
|-----------|--------|-----------------|------|----------|
| INF-DIS-02 | Product Goal | PRODUCT_GOAL | プロダクト目標、期間、状態 | リソース |
| INF-DIS-01 | Product Vision | PRODUCT_VISION | プロダクトの対象者、課題、目指す将来像 | リソース |
| INF-DIS-09 | 成功指標 | SUCCESS_METRIC | 指標の定義、基準値、目標値 | リソース |

## 7. 関係一覧

| 関係ID | 元情報ID | 元情報名 | 先情報ID | 先情報名 | 関係の種類 | 説明 |
|--------|----------|----------|----------|----------|------------|------|
| REL-01 | INF-DIS-01 | Product Vision | INF-DIS-02 | Product Goal | 1対多 | 持つ |
| REL-02 | INF-DIS-02 | Product Goal | INF-DIS-09 | 成功指標 | 1対多 | 持つ |

## 8. 関係の種類

関係の種類は以下の記号で表現します：

| 記号 | 意味 | 説明 |
|------|------|------|
| `||--o{` | 1対多 (1:N) | 左側の1つが右側の0個以上に関連 |
| `||--||` | 1対1 (1:1) | 左側の1つが右側の1つに関連 |
| `}o--o{` | 多対多 (N:M) | 左側の0個以上が右側の0個以上に関連 |
| `||--o|` | 1対1以上 (1:1+) | 左側の1つが右側の1個以上に関連 |

## 9. 参照情報

- イベント属性一覧: `2_RDRASpec/イベント/EVT-DIS-004 Product Goalが更新された_イベント属性一覧.md`
- イベント定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-01 プロダクトディスカバリー/04.システム/03.イベント/EVT-DIS-004 Product Goalが更新された.md`
- 論理データモデル: `2_RDRASpec/論理データモデル.md`
