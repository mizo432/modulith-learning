# Issue #821 UC-BL-015 受入条件を定義する 実装計画

## UC 要約（docs/22 UC-BL-015）
- アクター: ACT-02（PO）、ACT-04（開発チーム）。関連画面 SCR-011（User Story詳細）
- 前置条件: バックログ項目（INF-BL-01）が存在すること
- 基本フロー: SCR-011 で項目を選び「受入条件を定義」→ 期待される振る舞い、境界条件、テストケースを入力 → 保存 → システムが受入条件（INF-BL-02）を登録 → 完了メッセージ
- 代替フロー 4a: 必須項目が未入力ならエラーメッセージ
- 後置条件: INF-BL-02 が登録され、EVT-BL-011「受入条件が定義された」が発行される
- 制約: 期待される振る舞いは必須入力。各条件は500文字以内

## 照合結果（develop c636a762b 時点）
- 受入条件（INF-BL-02）の実装はバックエンド・フロントエンドとも無し（acceptanceCriteria の既存コードは #820 の業務ルールの受入条件フィールドのみで別物）
- INF-BL-02 属性一覧が正本: acceptance_id（PK）、backlog_item_id、condition_name（必須）、description（必須）、scenario（任意）、expected_result（任意）、created_at、updated_at。独立したリソースで、項目あたり複数件を持てる構造
- EVT-BL-011 属性（本体）: 関連項目、条件、発生日時。集約は受入条件
- SCR-011 画面属性一覧では受入条件は単一 String（必須、最大2000文字）とされ UC の制約（各条件500文字以内、3種の入力）と食い違う。#820 と同様に UC を優先し、相違は PR に明記する

## 設計判断
1. 独立エンティティ `AcceptanceCriterion` を spi に新設（テーブル `undecided_ag.acceptance_criteria`）。INF-BL-02 属性にそのまま従う。項目あたり複数件（backlog_item_id に一意制約なし）
2. バリデーションはエンティティで実施: conditionName・description は必須（null/空は例外）、全テキストは500文字以内。公開定数 `AcceptanceCriterion.TEXT_MAX_LENGTH = 500`
3. 権限はスクラムチームメンバー（PO/SM 含む）。`ScrumTeamSubset.isTeamMember` で判定し、非メンバーは `BacklogItemPermissionDeniedException`（403）。項目が無ければ `IllegalArgumentException`（400、#819/#820 の前例）
4. イベントは spi レコード `AcceptanceCriteriaDefined`（EVT-BL-011）: acceptanceCriterionId / backlogItemId / conditionName / actorEmployeeId / occurredAt。定義のたびに1回発行
5. API: POST `/api/v1/backlog-items/{backlogItemId}/acceptance-criteria`（CommandController、201 で作成した受入条件を返す）、GET 同パス（QueryController、一覧を created_at 昇順で返す）。CQRS 分離を守る
6. Flyway `V20261201130000__create_acceptance_criteria_table.sql` でテーブル新設（backlog_items は変更しないため BacklogItemMigrationMediumTest への影響なし）
7. FE: BacklogItemDetail に受入条件セクションを追加。一覧表示＋「受入条件を定義」ダイアログ（条件名・説明は必須、各500文字カウンタ付き、シナリオ・期待結果は任意）。成功時に「受入条件を定義しました。」を表示

## テストリスト（small: DefineAcceptanceCriterionCommandServiceTest）
- チームメンバーが受入条件を定義したとき、条件名・説明・シナリオ・期待結果と項目IDを持つ受入条件が保存される
- 受入条件を定義したとき、AcceptanceCriteriaDefined イベントが1回発行される
- シナリオと期待結果を省略したとき、null のまま受入条件が保存される
- 条件名が空白のとき、IllegalArgumentException となり保存されない
- 説明が空白のとき、IllegalArgumentException となり保存されない
- 条件名が501文字のとき、IllegalArgumentException となり保存されない
- 説明が501文字のとき、IllegalArgumentException となり保存されない
- チームメンバーでない従業員が定義したとき、BacklogItemPermissionDeniedException となり保存されない
- 存在しないバックログ項目に定義したとき、IllegalArgumentException となり保存されない

## テストリスト（medium: AcceptanceCriterionMediumTest）
- 定義した受入条件が永続化され、項目IDで一覧取得したとき作成順に返る
- 同じ項目に2件定義したとき、一覧に2件返る
- チームメンバーでない従業員が定義したとき、例外となり永続化されない

## テストリスト（frontend: AcceptanceCriterionSection.test.tsx）
- 受入条件が未定義のとき、未定義メッセージと定義ボタンが表示される
- 受入条件が定義済みのとき、条件名・説明・シナリオ・期待結果が一覧表示される
- 定義ダイアログで条件名と説明を入力して保存したとき、サービスが呼ばれ成功メッセージが通知される
- 条件名が空のとき、保存ボタンが無効になる
- 保存が失敗したとき、エラーメッセージが通知される

## Tidy First（フロントエンド、実装前に実施）
BacklogItemDetail.tsx は #819/#820 で肥大化しているため、振る舞いを変えずに小さな抽出を行う（実施内容は refactor コミットに記録する）

## 検証
- backend small 全件（cleanTest + --no-build-cache、XML 集計）
- 対象 medium（AcceptanceCriterionMediumTest）をローカル実行。全体 medium は CI で確認
- frontend: CI=true ./gradlew :frontend:npmBuild（npmTest 込み）
- package-lock.json の差分は戻してからコミットする

## Tidy First実施内容（フロントエンド）
- StoryPointOptionLabel を抽出（StoryPoint選択肢のラベル表示）
- SplitChildRow を抽出（分割ダイアログの子項目行）
- errorDetailOf ヘルパーを抽出し、APIエラー詳細の取得を9箇所で共通化
- いずれも振る舞い不変。Detail系テスト4 suites / 124 tests が変更前後で全PASS
