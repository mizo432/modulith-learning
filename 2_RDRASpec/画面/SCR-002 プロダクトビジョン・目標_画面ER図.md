# 画面ER図

プロダクトビジョン・目標画面で参照・更新する情報（エンティティ）間の関係を示すER図です。

## 1. 目的

本書は、AG-01 プロダクトディスカバリー業務領域のSCR-002 プロダクトビジョン・目標画面で扱う情報（エンティティ）間の関係を示すER図（エンティティ関係図）です。

画面が参照・更新する情報に焦点を当て、画面のデータ構造を視覚的に明確にします。

## 2. 画面概要

| 項目             | 内容 |
|------------------|------|
| 画面ID           | SCR-002 |
| 画面名           | プロダクトビジョン・目標 |
| 説明             | ビジョン、Product Goal、成功指標、仮説を管理する |
| 関連ユースケース | UC-DIS-001, UC-DIS-002, UC-DIS-003, UC-DIS-004, UC-DIS-005, UC-DIS-006, UC-DIS-010, UC-DIS-011, UC-DIS-012, UC-DIS-020, UC-DIS-021, UC-DIS-025, UC-DIS-026 |

## 3. PlantUML ER図（英語版）

```plantuml
@startuml
title SCR-002 Screen ER Diagram

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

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

entity "HYPOTHESIS" as HYPOTHESIS {
  * hypothesis_ID : VARCHAR <<not null>>
  issue_ID : VARCHAR <<not null>>
  title : VARCHAR
  hypothesis_content : VARCHAR
  verification_method : VARCHAR
  state : VARCHAR
  created_at : VARCHAR
  updated_at : VARCHAR
}

entity "EXPERIMENT_PLAN" as EXPERIMENT_PLAN {
  * experiment_plan_ID : VARCHAR <<not null>>
  hypothesis_ID : VARCHAR <<not null>>
  title : VARCHAR
  plan_content : VARCHAR
  result : VARCHAR
  learning : VARCHAR
  state : VARCHAR
  created_at : VARCHAR
}

PRODUCT_VISION ||--o{ PRODUCT_GOAL : has
PRODUCT_GOAL ||--o{ SUCCESS_METRIC : has
HYPOTHESIS ||--o{ EXPERIMENT_PLAN : has
@enduml
```

## 4. 日本語版 ER図

```plantuml
@startuml
title プロダクトビジョン・目標 画面ER図（日本語版）

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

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

entity "仮説" as HYPOTHESIS {
  * 仮説ID : VARCHAR <<not null>>
  関連課題ID : VARCHAR <<not null>>
  タイトル : VARCHAR
  仮説内容 : VARCHAR
  検証方法 : VARCHAR
  状態(仮説状態) : VARCHAR
  作成日 : VARCHAR
  更新日 : VARCHAR
}

entity "実験計画" as EXPERIMENT_PLAN {
  * 実験計画ID : VARCHAR <<not null>>
  関連仮説ID : VARCHAR <<not null>>
  タイトル : VARCHAR
  計画内容 : VARCHAR
  結果 : VARCHAR
  学び : VARCHAR
  状態 : VARCHAR
  作成日 : VARCHAR
}

PRODUCT_VISION ||--o{ PRODUCT_GOAL : 持つ
PRODUCT_GOAL ||--o{ SUCCESS_METRIC : 持つ
HYPOTHESIS ||--o{ EXPERIMENT_PLAN : 持つ
@enduml
```

## 5. 画面が参照・更新する情報一覧

| 情報ID    | 情報名 | 英語名          | 操作種類 | 説明 |
|-----------|--------|-----------------|----------|------|
| INF-DIS-01 | Product Vision | PRODUCT_VISION | 作成、参照、更新 | プロダクトの対象者、課題、目指す将来像 |
| INF-DIS-02 | Product Goal | PRODUCT_GOAL | 作成、参照、更新 | プロダクト目標、期間、状態 |
| INF-DIS-09 | 成功指標 | SUCCESS_METRIC | 作成、参照、更新 | 指標の定義、基準値、目標値 |
| INF-DIS-05 | 仮説 | HYPOTHESIS | 作成、参照、更新 | 課題に対する検証可能な仮説 |
| INF-DIS-11 | 実験計画 | EXPERIMENT_PLAN | 作成、参照、更新 | 実験計画、結果、学び |

## 6. 情報（エンティティ）一覧

| 情報ID    | 情報名 | 英語名          | 説明 | 情報種類 |
|-----------|--------|-----------------|------|----------|
| INF-DIS-01 | Product Vision | PRODUCT_VISION | プロダクトの対象者、課題、目指す将来像 | リソース |
| INF-DIS-02 | Product Goal | PRODUCT_GOAL | プロダクト目標、期間、状態 | リソース |
| INF-DIS-09 | 成功指標 | SUCCESS_METRIC | 指標の定義、基準値、目標値 | リソース |
| INF-DIS-05 | 仮説 | HYPOTHESIS | 課題に対する検証可能な仮説 | リソース |
| INF-DIS-11 | 実験計画 | EXPERIMENT_PLAN | 実験計画、結果、学び | リソース |

## 7. 関係一覧

| 関係ID | 元情報ID | 元情報名 | 先情報ID | 先情報名 | 関係の種類 | 説明 |
|--------|----------|----------|----------|----------|------------|------|
| REL-01 | INF-DIS-01 | Product Vision | INF-DIS-02 | Product Goal | 1対多 | 持つ |
| REL-02 | INF-DIS-02 | Product Goal | INF-DIS-09 | 成功指標 | 1対多 | 持つ |
| REL-03 | INF-DIS-05 | 仮説 | INF-DIS-11 | 実験計画 | 1対多 | 持つ |

## 8. 関係の種類

関係の種類は以下の記号で表現します：

| 記号 | 意味 | 説明 |
|------|------|------|
| `||--o{` | 1対多 (1:N) | 左側の1つが右側の0個以上に関連 |
| `||--||` | 1対1 (1:1) | 左側の1つが右側の1つに関連 |
| `}o--o{` | 多対多 (N:M) | 左側の0個以上が右側の0個以上に関連 |
| `||--o|` | 1対1以上 (1:1+) | 左側の1つが右側の1個以上に関連 |

## 9. 参照情報

- 画面属性一覧: `2_RDRASpec/画面/SCR-002 プロダクトビジョン・目標_画面属性一覧.md`
- 論理データモデル: `2_RDRASpec/論理データモデル.md`
- 項目辞書: `2_RDRASpec/項目辞書.md`
- 画面照会: `2_RDRASpec/画面照会.json`
