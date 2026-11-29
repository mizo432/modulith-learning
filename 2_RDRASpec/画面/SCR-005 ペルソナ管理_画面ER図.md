# 画面ER図

ペルソナ管理画面で参照・更新する情報（エンティティ）間の関係を示すER図です。

## 1. 目的

本書は、AG-01 プロダクトディスカバリー業務領域のSCR-005 ペルソナ管理画面で扱う情報（エンティティ）間の関係を示すER図（エンティティ関係図）です。

画面が参照・更新する情報に焦点を当て、画面のデータ構造を視覚的に明確にします。

## 2. 画面概要

| 項目             | 内容 |
|------------------|------|
| 画面ID           | SCR-005 |
| 画面名           | ペルソナ管理 |
| 説明             | ユーザー像、ニーズ、前提、根拠を整理する |
| 関連ユースケース | UC-DIS-017, UC-DIS-018 |

## 3. PlantUML ER図（英語版）

```plantuml
@startuml
title SCR-005 Screen ER Diagram

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

entity "PERSONA" as PERSONA {
  * persona_ID : VARCHAR <<not null>>
  name : VARCHAR
  age : DOUBLE
  occupation : VARCHAR
  needs : VARCHAR
  usage_context : VARCHAR
  created_at : VARCHAR
}

@enduml
```

## 4. 日本語版 ER図

```plantuml
@startuml
title ペルソナ管理 画面ER図（日本語版）

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

entity "ペルソナ" as PERSONA {
  * ペルソナID : VARCHAR <<not null>>
  名前 : VARCHAR
  年齢 : DOUBLE
  職業 : VARCHAR
  ニーズ : VARCHAR
  利用状況 : VARCHAR
  作成日 : VARCHAR
}

@enduml
```

## 5. 画面が参照・更新する情報一覧

| 情報ID    | 情報名 | 英語名          | 操作種類 | 説明 |
|-----------|--------|-----------------|----------|------|
| INF-DIS-07 | ペルソナ | PERSONA | 参照 | ユーザー像、ニーズ、利用状況 |

## 6. 情報（エンティティ）一覧

| 情報ID    | 情報名 | 英語名          | 説明 | 情報種類 |
|-----------|--------|-----------------|------|----------|
| INF-DIS-07 | ペルソナ | PERSONA | ユーザー像、ニーズ、利用状況 | リソース |

## 7. 関係一覧

| 関係ID | 元情報ID | 元情報名 | 先情報ID | 先情報名 | 関係の種類 | 説明 |
|--------|----------|----------|----------|----------|------------|------|
| - | - | - | - | - | - | - |

## 8. 関係の種類

関係の種類は以下の記号で表現します：

| 記号 | 意味 | 説明 |
|------|------|------|
| `||--o{` | 1対多 (1:N) | 左側の1つが右側の0個以上に関連 |
| `||--||` | 1対1 (1:1) | 左側の1つが右側の1つに関連 |
| `}o--o{` | 多対多 (N:M) | 左側の0個以上が右側の0個以上に関連 |
| `||--o|` | 1対1以上 (1:1+) | 左側の1つが右側の1個以上に関連 |

## 9. 参照情報

- 画面属性一覧: `2_RDRASpec/画面/SCR-005 ペルソナ管理_画面属性一覧.md`
- 論理データモデル: `2_RDRASpec/論理データモデル.md`
- 項目辞書: `2_RDRASpec/項目辞書.md`
- 画面照会: `2_RDRASpec/画面照会.json`
