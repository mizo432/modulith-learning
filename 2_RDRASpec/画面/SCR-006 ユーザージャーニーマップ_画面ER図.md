# 画面ER図

ユーザージャーニーマップ画面で参照・更新する情報（エンティティ）間の関係を示すER図です。

## 1. 目的

本書は、AG-01 プロダクトディスカバリー業務領域のSCR-006 ユーザージャーニーマップ画面で扱う情報（エンティティ）間の関係を示すER図（エンティティ関係図）です。

画面が参照・更新する情報に焦点を当て、画面のデータ構造を視覚的に明確にします。

## 2. 画面概要

| 項目             | 内容 |
|------------------|------|
| 画面ID           | SCR-006 |
| 画面名           | ユーザージャーニーマップ |
| 説明             | フェーズ、行動、タッチポイント、ペイン、機会を可視化する |
| 関連ユースケース | UC-DIS-08 |

## 3. PlantUML ER図（英語版）

```plantuml
@startuml
title SCR-006 Screen ER Diagram

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

entity "USER_JOURNEY" as USER_JOURNEY {
  * user_journey_ID : VARCHAR <<not null>>
  persona_ID : VARCHAR <<not null>>
  title : VARCHAR
  scene : VARCHAR
  action : VARCHAR
  problem : VARCHAR
  emotion : VARCHAR
  opportunity : VARCHAR
  created_at : VARCHAR
}

entity "PERSONA" as PERSONA {
  * persona_ID : VARCHAR <<not null>>
  name : VARCHAR
  age : DOUBLE
  occupation : VARCHAR
  needs : VARCHAR
  usage_context : VARCHAR
  created_at : VARCHAR
}

PERSONA ||--o{ USER_JOURNEY : has
@enduml
```

## 4. 日本語版 ER図

```plantuml
@startuml
title ユーザージャーニーマップ 画面ER図（日本語版）

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

entity "ユーザージャーニー" as USER_JOURNEY {
  * ユーザージャーニーID : VARCHAR <<not null>>
  関連ペルソナID : VARCHAR <<not null>>
  タイトル : VARCHAR
  シーン : VARCHAR
  行動 : VARCHAR
  課題 : VARCHAR
  感情 : VARCHAR
  機会 : VARCHAR
  作成日 : VARCHAR
}

entity "ペルソナ" as PERSONA {
  * ペルソナID : VARCHAR <<not null>>
  名前 : VARCHAR
  年齢 : DOUBLE
  職業 : VARCHAR
  ニーズ : VARCHAR
  利用状況 : VARCHAR
  作成日 : VARCHAR
}

PERSONA ||--o{ USER_JOURNEY : 持つ
@enduml
```

## 5. 画面が参照・更新する情報一覧

| 情報ID    | 情報名 | 英語名          | 操作種類 | 説明 |
|-----------|--------|-----------------|----------|------|
| INF-DIS-08 | ユーザージャーニー | USER_JOURNEY | 参照 | 利用者の行動、課題、感情、機会 |
| INF-DIS-07 | ペルソナ | PERSONA | 参照 | ユーザー像、ニーズ、利用状況 |

## 6. 情報（エンティティ）一覧

| 情報ID    | 情報名 | 英語名          | 説明 | 情報種類 |
|-----------|--------|-----------------|------|----------|
| INF-DIS-08 | ユーザージャーニー | USER_JOURNEY | 利用者の行動、課題、感情、機会 | リソース |
| INF-DIS-07 | ペルソナ | PERSONA | ユーザー像、ニーズ、利用状況 | リソース |

## 7. 関係一覧

| 関係ID | 元情報ID | 元情報名 | 先情報ID | 先情報名 | 関係の種類 | 説明 |
|--------|----------|----------|----------|----------|------------|------|
| REL-01 | INF-DIS-07 | ペルソナ | INF-DIS-08 | ユーザージャーニー | 1対多 | 持つ |

## 8. 関係の種類

関係の種類は以下の記号で表現します：

| 記号 | 意味 | 説明 |
|------|------|------|
| `||--o{` | 1対多 (1:N) | 左側の1つが右側の0個以上に関連 |
| `||--||` | 1対1 (1:1) | 左側の1つが右側の1つに関連 |
| `}o--o{` | 多対多 (N:M) | 左側の0個以上が右側の0個以上に関連 |
| `||--o|` | 1対1以上 (1:1+) | 左側の1つが右側の1個以上に関連 |

## 9. 参照情報

- 画面属性一覧: `2_RDRASpec/画面/SCR-006 ユーザージャーニーマップ_画面属性一覧.md`
- 論理データモデル: `2_RDRASpec/論理データモデル.md`
- 項目辞書: `2_RDRASpec/項目辞書.md`
- 画面照会: `2_RDRASpec/画面照会.json`
