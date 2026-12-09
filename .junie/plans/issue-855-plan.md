# Issue #855 UC-DIS-020 成功指標を登録する 実装計画

## 対象

- UC-DIS-020「成功指標を登録する」（RDRA: AG-01 プロダクトディスカバリー）
- 作成対象は INF-DIS-09 成功指標。登録後に EVT-DIS-015「成功指標が登録された」を発行する
- 入力は指標名・定義・基準値・目標値・データ元・更新頻度（UC 基本フロー 3）。必須は指標名・定義（制約 1）、基準値・目標値は数値（制約 2）

## 調査結果（2026-12-09）

- productDiscovery に成功指標の集約は存在しない（新規集約）
- RDRA 資料間の食い違い:
  - 所属先: 物理データモデルは success_metric.product_goal_id（NOT NULL、product_goal への FK）／INF-DIS-09 は Product Vision に多対 1、INF-DIS-12 で Product Goal と多対多。UC の入力には所属先の記載なし
  - 定義: UC 制約 1・INF-DIS-09 は必須／項目辞書 2.3・物理データモデルに定義の列が無い。EVT-DIS-015 は最大 2000
  - 単位（unit）: 項目辞書・物理データモデルにある（任意、20 文字）／UC 入力・EVT には無い
  - 指標名の最大長: 項目辞書 100／EVT-DIS-015 500。データ元: 項目辞書 200（物理名 data_source）
  - 基準値・目標値: 項目辞書・物理データモデルは NUMERIC(20,4)（整数部 16 桁＋小数 4 桁）、業務上の範囲・負値の可否は要確認／INF・EVT は Double
  - 更新頻度: 項目辞書はカテゴリー（CS-CODE、VARCHAR(50)、値は DB 保持 ADR-004、初期値集合は要確認）／INF・EVT は Enum（手動・日次・週次・月次、初期値 手動）
  - 状態: INF-DIS-09 は 下書き／確定／更新中、項目辞書・物理データモデルに状態列なし
  - EVT-DIS-015 の登録者（registrant）: 情報・物理データモデルに無く、先例のイベントにも登録者は含めていない

## 設計判断

| # | 判断 | 根拠（優先した資料） |
|---|------|---------------------|
| 1 | 成功指標は Product Goal に属する。product_goal_id を必須入力とし、存在しない場合は EntityNotFoundException→404。INF-DIS-12 の多対多対応表は本 Issue 対象外 | テーブル構造・関連は物理データモデルが正 |
| 2 | 定義は必須。物理データモデルに列が無いため definition 列（TEXT NOT NULL）を追加する。最大長は項目辞書に定義が無いため本文系の対応（TEXT・上限なし）に従う | 必須性は UC 制約 1 が正。型は物理データモデル 2 章（本文系→TEXT）。EVT の 2000 は桁数の正本にしない |
| 3 | 指標名は必須・最大 100 文字、データ元は任意・最大 200 文字、単位は任意・最大 20 文字（任意入力として含める） | 項目辞書 2.3 |
| 4 | 基準値・目標値は任意の数値（BigDecimal、NUMERIC(20,4)）。整数部 16 桁・小数部 4 桁を超える値は 400。範囲・負値・大小関係の検証は行わない（要確認のため） | 項目辞書 2.3・物理データモデル（Issue #567 で大小関係は一律にしない） |
| 5 | 更新頻度は任意のカテゴリーコードとして保持し、CS-CODE 形式（`^[A-Z_]+$`）と最大 50 文字を検証する。カテゴリーマスタ・初期値集合・存在チェックは対象外 | 項目辞書 2.3・ADR-004（#849 の影響範囲・連絡方法と同じ扱い） |
| 6 | 状態は持たない | 項目辞書・物理データモデル |
| 7 | テーブルは undecided_ag.success_metrics（id, product_goal_id, name, definition, unit, baseline, target_value, data_source, update_frequency, created_at, updated_at）。product_goals への FK（ON DELETE RESTRICT）と product_goal_id のインデックスを張る。version 列なし | 物理データモデル。テーブル名の複数形・id 列名・version 列なしは先例（hypotheses 等）に倣う |
| 8 | イベント SuccessMetricRegistered(successMetricId, productGoalId, name, definition, unit, baseline, targetValue, dataSource, updateFrequency, occurredAt)。登録者は含めない | #1〜#7 と整合。EVT の属性一覧は正本にしない。先例 #849 |
| 9 | API は POST /api/v1/success-metrics（productGoalId はボディ）→ 200 + SuccessMetricResponse。IAE／Bean Validation 違反／数値でない入力→400、Product Goal 不在→404（いずれも RFC 9457） | 先例 #845（仮説：関連課題をボディで指定、404） |

- 任意項目の空文字・空白のみは null に正規化する（#848／#849 と同じ）
- 長さ・桁の制約は SuccessMetric の定数（NAME_MAX_LENGTH=100、UNIT_MAX_LENGTH=20、DATA_SOURCE_MAX_LENGTH=200、CATEGORY_CODE_MAX_LENGTH=50、CATEGORY_CODE_PATTERN、METRIC_VALUE_PRECISION=20、METRIC_VALUE_SCALE=4、METRIC_VALUE_INTEGER_DIGITS=16）を単一の情報源とする（ADR-002）
- 参照系は対象外。コマンドコントローラが登録結果を返すため SuccessMetricQueryService#findById のみ用意する
- フロントエンドは対象外
- 項目辞書・物理データモデルへの反映（definition 列の追加、テーブル名）は本 Issue では行わず、別途の資料更新で追随させる

## Tidy First

- 新規集約の追加で既存コードの変更は不要。CommandPreconditions（checkRequiredText／normalizeOptionalText）を再利用する。refactor コミットは作らない

## 実装内容

- spi: SuccessMetric、SuccessMetricRegistered
- internal: SuccessMetricRepository、command/RegisterSuccessMetricCommand・RegisterSuccessMetricCommandService・SuccessMetricInputs、query/SuccessMetricQueryService、presentation/RegisterSuccessMetricRequest・SuccessMetricResponse・SuccessMetricResponseConverter・SuccessMetricCommandController・SuccessMetricExceptionHandler（IAE→400、EntityNotFound→404、RFC 9457）
- Flyway: ag/V20261209150000__add_success_metrics_table.sql

## テスト（TDD、AssertJ）

- small: RegisterSuccessMetricCommandServiceTest（全項目保存・任意項目省略／空白→null・イベント発行・Product Goal 不在→404 相当・Product Goal ID 必須・指標名必須・定義必須・指標名 100／単位 20／データ元 200／更新頻度 50 文字境界・コード形式違反・基準値／目標値の整数部 16 桁・小数部 4 桁境界）
- medium: SuccessMetricMediumTest（保存と参照、イベント発行、Product Goal 不在）、SuccessMetricCommandEndpointMediumTest（POST 200・必須欠落 400・桁超過 400・数値でない基準値 400・コード形式違反 400・Product Goal 不在 404 Problem Details）

## 検証

- 対象 small／medium、backend small 全体（:backend:test）。マイグレーションは Testcontainers の PostgreSQL に適用して確認
