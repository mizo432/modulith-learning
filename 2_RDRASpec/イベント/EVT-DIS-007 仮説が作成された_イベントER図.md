# イベントER図

仮説が作成されたイベントで参照・更新する情報（エンティティ）間の関係を示すER図です。

## 1. 目的

本書は、AG-01 プロダクトディスカバリー業務領域のEVT-DIS-007 仮説が作成されたイベントで扱う情報（エンティティ）間の関係を示すER図（エンティティ関係図）です。

イベントが参照・更新する情報に焦点を当て、イベントのデータ構造を視覚的に明確にします。

## 2. イベント概要

| 項目             | 内容 |
|------------------|------|
| イベントID       | EVT-DIS-007 |
| イベント名       | 仮説が作成された |
| 説明             | 課題に対する検証可能な仮説と検証方法が定義された |
| 関連ユースケース | UC-DIS-010 |
| 発生元           | 手動（UC-DIS-010 の操作） |

## 3. PlantUML ER図（英語版）

```plantuml
@startuml
title EVT-DIS-007 Event ER Diagram

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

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

entity "ISSUE" as ISSUE {
  * issue_ID : VARCHAR <<not null>>
  title : VARCHAR
  background : VARCHAR
  impact : VARCHAR
  state : VARCHAR
  reporter : VARCHAR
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

ISSUE ||--o{ HYPOTHESIS : has
HYPOTHESIS ||--o{ EXPERIMENT_PLAN : has
@enduml
```

## 4. 日本語版 ER図

```plantuml
@startuml
title 仮説が作成された イベントER図（日本語版）

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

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

entity "課題" as ISSUE {
  * 課題ID : VARCHAR <<not null>>
  タイトル : VARCHAR
  背景 : VARCHAR
  影響 : VARCHAR
  状態(課題状態) : VARCHAR
  報告者 : VARCHAR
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

ISSUE ||--o{ HYPOTHESIS : 持つ
HYPOTHESIS ||--o{ EXPERIMENT_PLAN : 持つ
@enduml
```

## 5. イベントが参照・更新する情報一覧

| 情報ID    | 情報名 | 英語名          | 操作種類 | 説明 |
|-----------|--------|-----------------|----------|------|
| INF-DIS-05 | 仮説 | HYPOTHESIS | 作成 | 課題に対する検証可能な仮説 |
| INF-DIS-03 | 課題 | ISSUE | 参照 | 業務上の困りごとや繰り返し発生する問題 |
| INF-DIS-11 | 実験計画 | EXPERIMENT_PLAN | 参照 | 実験計画、結果、学び |

## 6. 情報（エンティティ）一覧

| 情報ID    | 情報名 | 英語名          | 説明 | 情報種類 |
|-----------|--------|-----------------|------|----------|
| INF-DIS-05 | 仮説 | HYPOTHESIS | 課題に対する検証可能な仮説 | リソース |
| INF-DIS-03 | 課題 | ISSUE | 業務上の困りごとや繰り返し発生する問題 | リソース |
| INF-DIS-11 | 実験計画 | EXPERIMENT_PLAN | 実験計画、結果、学び | リソース |

## 7. 関係一覧

| 関係ID | 元情報ID | 元情報名 | 先情報ID | 先情報名 | 関係の種類 | 説明 |
|--------|----------|----------|----------|----------|------------|------|
| REL-01 | INF-DIS-03 | 課題 | INF-DIS-05 | 仮説 | 1対多 | 持つ |
| REL-02 | INF-DIS-05 | 仮説 | INF-DIS-11 | 実験計画 | 1対多 | 持つ |

## 8. 関係の種類

関係の種類は以下の記号で表現します：

| 記号 | 意味 | 説明 |
|------|------|------|
| `||--o{` | 1対多 (1:N) | 左側の1つが右側の0個以上に関連 |
| `||--||` | 1対1 (1:1) | 左側の1つが右側の1つに関連 |
| `}o--o{` | 多対多 (N:M) | 左側の0個以上が右側の0個以上に関連 |
| `||--o|` | 1対1以上 (1:1+) | 左側の1つが右側の1個以上に関連 |

## 9. 参照情報

- イベント属性一覧: `2_RDRASpec/イベント/EVT-DIS-007 仮説が作成された_イベント属性一覧.md`
- イベント定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-01 プロダクトディスカバリー/04.システム/03.イベント/EVT-DIS-007 仮説が作成された.md`
- 論理データモデル: `2_RDRASpec/論理データモデル.md`
