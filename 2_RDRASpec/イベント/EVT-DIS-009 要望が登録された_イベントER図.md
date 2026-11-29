# イベントER図

要望が登録されたイベントで参照・更新する情報（エンティティ）間の関係を示すER図です。

## 1. 目的

本書は、AG-01 プロダクトディスカバリー業務領域のEVT-DIS-009 要望が登録されたイベントで扱う情報（エンティティ）間の関係を示すER図（エンティティ関係図）です。

イベントが参照・更新する情報に焦点を当て、イベントのデータ構造を視覚的に明確にします。

## 2. イベント概要

| 項目             | 内容 |
|------------------|------|
| イベントID       | EVT-DIS-009 |
| イベント名       | 要望が登録された |
| 説明             | 顧客や利用者から受けた意見・要望が記録された |
| 関連ユースケース | UC-DIS-013 |
| 発生元           | 手動（UC-DIS-013 の操作） |

## 3. PlantUML ER図（英語版）

```plantuml
@startuml
title EVT-DIS-009 Event ER Diagram

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

entity "REQUEST" as REQUEST {
  * request_ID : VARCHAR <<not null>>
  issue_ID : VARCHAR <<not null>>
  title : VARCHAR
  content : VARCHAR
  source : VARCHAR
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

entity "KANO_EVALUATION" as KANO_EVALUATION {
  * kano_evaluation_ID : VARCHAR <<not null>>
  request_ID : VARCHAR <<not null>>
  question_ID : VARCHAR
  functional_question : VARCHAR
  non_functional_question : VARCHAR
  response_count : DOUBLE
  classification : VARCHAR
  created_at : VARCHAR
}

ISSUE ||--o{ REQUEST : has
REQUEST ||--o{ KANO_EVALUATION : has
@enduml
```

## 4. 日本語版 ER図

```plantuml
@startuml
title 要望が登録された イベントER図（日本語版）

skinparam entity {
  BackgroundColor #F8FAFC
  BorderColor #475569
  FontColor #0F172A
}
skinparam arrowColor #475569
skinparam shadowing false

entity "要望" as REQUEST {
  * 要望ID : VARCHAR <<not null>>
  関連課題ID : VARCHAR <<not null>>
  タイトル : VARCHAR
  内容 : VARCHAR
  情報源 : VARCHAR
  状態(要望状態) : VARCHAR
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

entity "Kano評価結果" as KANO_EVALUATION {
  * Kano評価ID : VARCHAR <<not null>>
  関連要望ID : VARCHAR <<not null>>
  質問票ID : VARCHAR
  充足質問 : VARCHAR
  不充足質問 : VARCHAR
  回答数 : DOUBLE
  分類結果(Kanoカテゴリ) : VARCHAR
  作成日 : VARCHAR
}

ISSUE ||--o{ REQUEST : 持つ
REQUEST ||--o{ KANO_EVALUATION : 持つ
@enduml
```

## 5. イベントが参照・更新する情報一覧

| 情報ID    | 情報名 | 英語名          | 操作種類 | 説明 |
|-----------|--------|-----------------|----------|------|
| INF-DIS-04 | 要望 | REQUEST | 作成 | 顧客や利用者から受けた意見 |
| INF-DIS-03 | 課題 | ISSUE | 参照 | 業務上の困りごとや繰り返し発生する問題 |
| INF-DIS-10 | Kano評価結果 | KANO_EVALUATION | 参照 | 要望のKano分類結果 |

## 6. 情報（エンティティ）一覧

| 情報ID    | 情報名 | 英語名          | 説明 | 情報種類 |
|-----------|--------|-----------------|------|----------|
| INF-DIS-04 | 要望 | REQUEST | 顧客や利用者から受けた意見 | リソース |
| INF-DIS-03 | 課題 | ISSUE | 業務上の困りごとや繰り返し発生する問題 | リソース |
| INF-DIS-10 | Kano評価結果 | KANO_EVALUATION | 要望のKano分類結果 | リソース |

## 7. 関係一覧

| 関係ID | 元情報ID | 元情報名 | 先情報ID | 先情報名 | 関係の種類 | 説明 |
|--------|----------|----------|----------|----------|------------|------|
| REL-01 | INF-DIS-03 | 課題 | INF-DIS-04 | 要望 | 1対多 | 持つ |
| REL-02 | INF-DIS-04 | 要望 | INF-DIS-10 | Kano評価結果 | 1対多 | 持つ |

## 8. 関係の種類

関係の種類は以下の記号で表現します：

| 記号 | 意味 | 説明 |
|------|------|------|
| `||--o{` | 1対多 (1:N) | 左側の1つが右側の0個以上に関連 |
| `||--||` | 1対1 (1:1) | 左側の1つが右側の1つに関連 |
| `}o--o{` | 多対多 (N:M) | 左側の0個以上が右側の0個以上に関連 |
| `||--o|` | 1対1以上 (1:1+) | 左側の1つが右側の1個以上に関連 |

## 9. 参照情報

- イベント属性一覧: `2_RDRASpec/イベント/EVT-DIS-009 要望が登録された_イベント属性一覧.md`
- イベント定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-01 プロダクトディスカバリー/04.システム/03.イベント/EVT-DIS-009 要望が登録された.md`
- 論理データモデル: `2_RDRASpec/論理データモデル.md`
