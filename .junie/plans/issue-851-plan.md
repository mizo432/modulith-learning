# Issue #851 UC-DIS-016 ステークホルダーを参照する 実装計画

## 対象

- UC-DIS-016「ステークホルダーを参照する」（RDRA: AG-01 プロダクトディスカバリー）
- 参照対象は INF-DIS-06 ステークホルダー。関連画面は SCR-003（ステークホルダー管理）

## 前提

- #849 で Stakeholder 集約（undecided_ag.stakeholders、version 列なし・状態なし）と StakeholderQueryService#findById（登録後の再読込用）が用意済み
- #850 で PUT /api/v1/stakeholders/{stakeholderId} を実装済み

## 調査結果（2026-12-09）

- UC-DIS-016: 説明は「登録されたステークホルダーの一覧・詳細を確認する」。基本フローは一覧表示→選択→詳細表示。代替フロー・関連イベントはなし。制約は「表示権限」のみ
- SCR-003: 検索・フィルター領域に「名前、組織、関心度で検索・絞り込み」。ただし検索は画面操作 4「検索」として参照（操作 3）とは別に定義されている
- Stakeholder には状態・関心度の属性がない。影響範囲・連絡方法はカテゴリー（ADR-004）のコード値で、ADR-004 によりカテゴリーは検索条件として使用する
- 先例: #841 ProductGoal 参照、#844 課題参照、#847 仮説参照（一覧＋単体、フィルタ任意、新着順、404 は RFC 9457、キーワード検索・ページングは対象外）

## 判断

| # | 論点 | 判断 | 根拠 |
|---|------|------|------|
| 1 | 単体取得 | GET /api/v1/stakeholders/{stakeholderId}。存在しなければ EntityNotFoundException → 404（RFC 9457）。数値でない ID は 400 | 依頼の指示、#841／#844／#847 の先例 |
| 2 | 一覧のフィルタ | GET /api/v1/stakeholders?impactScope=&contactMethod=。両方任意・完全一致（未指定は絞り込まない） | UC に明記なし。ステークホルダーには状態がないため、ADR-004 で検索条件として位置づけられたカテゴリー（影響範囲・連絡方法）を条件にする。SCR-003 の「関心度」は属性がなく、プロダクトへの影響度を表す影響範囲で代替する |
| 3 | カテゴリーコードの形式検証 | 行わない（形式外のコードは該当なしで空の一覧） | カテゴリーは処理の分岐に使わないデータ（ADR-004）。enum ではないため未定義値の 400 判定はできない |
| 4 | 並び順 | registeredAt 降順（新着順）、同時刻は id 降順。ページングなし | #844／#847 の作成日時降順に倣う。ステークホルダーの作成日時列は registered_at |
| 5 | 名前・組織のキーワード検索・ページング | 対象外 | UC-DIS-016 の記述になく、SCR-003 では別操作「検索」。#847 判断 #4 の前例 |
| 6 | 表示権限（制約1） | 本 Issue では扱わない | 認証・認可は API Gateway／authorization に寄せる規約 |

## Tidy First

- 不要。変更は StakeholderQueryService へのメソッド追加、StakeholderRepository への派生クエリ追加、StakeholderExceptionHandler の assignableTypes への QueryController 追加のみ

## 実装内容

- internal: StakeholderRepository に派生クエリを追加（findByImpactScope／findByContactMethod／findByImpactScopeAndContactMethod、いずれも Sort 引数）
- internal/query: StakeholderQueryService#search(impactScope, contactMethod)（null は条件なし。並びは registeredAt 降順→id 降順）
- internal/presentation: StakeholderQueryController（GET 一覧・GET 単体）。コマンド系とは分ける（CQRS）
- StakeholderExceptionHandler の assignableTypes に StakeholderQueryController を追加
- パス変数の ID は string として受け、Long.parseLong で変換（非数値は NumberFormatException＝IllegalArgumentException → 400）

## テスト（TDD、AssertJ のみ）

- small: StakeholderQueryServiceTest（条件の組み合わせでリポジトリの呼び分け、並び順の指定）
- small: StakeholderQueryControllerTest（単体 200・404・非数値 400、一覧の条件の受け渡し）
- medium: StakeholderQueryMediumTest（単体取得、一覧の並び、影響範囲・連絡方法での絞り込み）

## 検証

- 対象 small／medium（*Stakeholder*）、backend small 全体（:backend:test）
