# イベントER図

ペルソナが作成されたイベントで参照・更新する情報（エンティティ）間の関係を示すER図です。

## 1. 目的

本書は、AG-01 プロダクトディスカバリー業務領域のEVT-DIS-012 ペルソナが作成されたイベントで扱う情報（エンティティ）間の関係を示すER図（エンティティ関係図）です。

イベントが参照・更新する情報に焦点を当て、イベントのデータ構造を視覚的に明確にします。

## 2. イベント概要

| 項目             | 内容 |
|------------------|------|
| イベントID       | EVT-DIS-012 |
| イベント名       | ペルソナが作成された |
| 説明             | ユーザー像、ニーズ、利用状況が定義された |
| 関連ユースケース | UC-DIS-017 |
| 発生元           | 手動（UC-DIS-017 の操作） |

## 3. PlantUML ER図（英語版）

```plantuml
@startuml
title EVT-DIS-012 Event ER Diagram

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

PERSONA ||--o{ USER_JOURNEY : has
@enduml
```

## 4. 日本語版 ER図

```plantuml
@startuml
title ペルソナが作成された イベントER図（日本語版）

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

PERSONA ||--o{ USER_JOURNEY : 持つ
@enduml
```

## 5. イベントが参照・更新する情報一覧

| 情報ID    | 情報名 | 英語名          | 操作種類 | 説明 |
|-----------|--------|-----------------|----------|------|
| INF-DIS-07 | ペルソナ | PERSONA | 作成 | ユーザー像、ニーズ、利用状況 |
| INF-DIS-08 | ユーザージャーニー | USER_JOURNEY | 参照 | 利用者の行動、課題、感情、機会 |

## 6. 情報（エンティティ）一覧

| 情報ID    | 情報名 | 英語名          | 説明 | 情報種類 |
|-----------|--------|-----------------|------|----------|
| INF-DIS-07 | ペルソナ | PERSONA | ユーザー像、ニーズ、利用状況 | リソース |
| INF-DIS-08 | ユーザージャーニー | USER_JOURNEY | 利用者の行動、課題、感情、機会 | リソース |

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

- イベント属性一覧: `2_RDRASpec/イベント/EVT-DIS-012 ペルソナが作成された_イベント属性一覧.md`
- イベント定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-01 プロダクトディスカバリー/04.システム/03.イベント/EVT-DIS-012 ペルソナが作成された.md`
- 論理データモデル: `2_RDRASpec/論理データモデル.md`
