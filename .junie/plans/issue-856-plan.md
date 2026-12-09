# Issue #856 UC-DIS-021 成功指標を更新する 実装計画

## 対象

- UC-DIS-021「成功指標を更新する」（RDRA: AG-01 プロダクトディスカバリー）
- 更新対象は INF-DIS-09 成功指標、更新後に EVT-DIS-016「成功指標が更新された」を発行する

## 前提

- origin/develop を基点にする（#855 SuccessMetric 集約と登録 API はマージ済み、PR #1209）
- #855 で確定した仕様（spi/SuccessMetric、テーブル undecided_ag.success_metrics、product_goal_id 必須・更新不可、name 必須100／definition 必須 TEXT／unit 任意20／baseline・target_value 任意 NUMERIC(20,4)／data_source 任意200／update_frequency 任意・カテゴリーコード50、version 列・状態なし）を前提にする
- 更新の型は #843（課題）・#846（仮説）・#850（ステークホルダー）に倣う

## 調査結果（2026-12-09）

- UC-DIS-021: 説明は「既存の成功指標の値・目標値を修正する」。前置条件は「ログイン済み」「成功指標が存在する」。基本フロー 4 は「基準値、目標値、データ元、更新頻度を修正する」。代替フローは必須項目未入力でエラー。制約は「指標名、定義は必須入力」「基準値、目標値は数値入力」。後置条件で EVT-DIS-016 を発行
- 食い違い:
  - 基本フロー 4 は修正対象を基準値・目標値・データ元・更新頻度に絞っているが、制約 1 では指標名・定義を必須入力としている
  - EVT-DIS-016 の桁数（指標名 500、定義 2000）・型（Double、更新頻度 Enum）は項目辞書 2.3（name 100、NUMERIC(20,4)、更新頻度はカテゴリー）と食い違う
  - EVT-DIS-016 のペイロード名（metricId／metricName）と必須性（指標名・定義が任意）、単位・所属 Product Goal の欠落は #855 の SuccessMetricRegistered と食い違う

## 判断

| # | 論点 | 判断 | 根拠（優先した資料） |
|---|------|------|---------------------|
| 1 | 桁数 | 項目辞書 2.3 に従う（登録時と同じ SuccessMetric の定数）。EVT の桁数・型は採らない | 桁数は項目辞書が正 |
| 2 | 必須性 | 指標名・定義は必須、単位・基準値・目標値・データ元・更新頻度は任意（空白は null） | 必須性はユースケース記述（UC-DIS-021 制約 1）が正。登録時と同じ |
| 3 | 更新可能項目 | 指標名・定義・単位・基準値・目標値・データ元・更新頻度。所属 Product Goal（product_goal_id は updatable=false）と登録日時は変更しない | 制約 1 で指標名・定義が入力対象であることと整合。所属の付け替えは UC に無い |
| 4 | 入力検証 | 登録時と同じルール（SuccessMetricInputs を再利用。数値の桁、カテゴリーコードは形式と長さのみ）。違反は IllegalArgumentException（400） | #855 の確定仕様 |
| 5 | API | PUT /api/v1/success-metrics/{successMetricId}、200 + 再読込した SuccessMetricResponse。不在は EntityNotFoundException（404）、Bean Validation 違反・数値でない入力は 400、エラーは RFC 9457 | #843／#846／#850 の先例 |
| 6 | 更新イベント | SuccessMetricUpdated(successMetricId, productGoalId, name, definition, unit, baseline, targetValue, dataSource, updateFrequency, occurredAt)。EVT-DIS-016 のフィールド名は採らず登録イベントに揃える | #850 の先例（属性は登録イベントに準じる） |
| 7 | 楽観ロック | 入れない（@Version なし）。DB 変更なし | #855 の確定仕様、#850 の先例 |

## Tidy First

- 入力の検証・整形は #855 で SuccessMetricInputs に抽出済みのため、refactor コミットは作らない

## 実装内容

- spi: SuccessMetric#update(name, definition, unit, baseline, targetValue, dataSource, updateFrequency, updatedAt)、SuccessMetricUpdated
- internal/command: UpdateSuccessMetricCommand（@Data @Builder）、UpdateSuccessMetricCommandService（入力検証→IAE、対象不在→EntityNotFoundException、Clock・ApplicationEventPublisher）
- internal/presentation: UpdateSuccessMetricRequest（@NotBlank／@Size／@Digits）、SuccessMetricCommandController に PUT エンドポイント（EntityNotFoundException→404 は SuccessMetricExceptionHandler で対応済み）

## テスト（TDD、アサーションは AssertJ のみ）

- small: UpdateSuccessMetricCommandServiceTest（全項目更新・所属と登録日時不変・更新日時更新・イベント発行・任意項目の空白は null・必須チェック・各桁数の境界・コード形式・数値桁の境界・対象不在）
- medium: SuccessMetricMediumTest に更新と SuccessMetricUpdated 発行のケース、SuccessMetricCommandEndpointMediumTest に PUT のケース（200 で永続化、入力不備 400、数値でない基準値 400、不在 404、いずれも RFC 9457）

## 検証

- 対象 small／medium（`--tests '*SuccessMetric*'`）、backend small 全体（`:backend:test`）
