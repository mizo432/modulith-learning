# Issue #831 実装計画: UC-BL-029 Featureの進捗レポートを出力する

## 概要

- UC-BL-029「Featureの進捗レポートを出力する」、関連BUC BUC-BL-07、アクター ACT-02・ACT-05、関連情報 INF-BL-01・INF-BL-22、画面 SCR-012
- 前提条件: Featureダッシュボードが表示されていること、出力対象のFeatureが存在すること
- #829（ダッシュボード表示）・#830（フィルタ）の上に Feature 単体の進捗レポート出力を追加する。#830 と同じファイルを変更するため、ブランチは modulith-learning-830 に積み重ねる（スタックPR。#1137 マージ後に base を develop へ付け替える）

## 設計前提（判断して進める。PR本文に明記する）

- 出力形式は CSV のみとする（UTF-8、BOM付きで Excel でそのまま開ける）。UC の「PDF、Excelなど」は形式を固定していないため、新規依存を持ち込まず検証可能な CSV を採用する
- レポートは Feature 単体。内容は UC 基本フロー3 の項目: 基本情報（名前・状態・説明・最終更新・出力日時）、開発進捗（Story総数・完了・進行中・未着手）、価値の実現状況、提供準備状況、依存関係（総数・未解決数。未解決の依存が阻害要因）、リリース見通し
- リリース見通しは実体がないため提供準備状況から導出する（提供準備完了→提供可能、依存関係の解決待ち→依存関係の解決後に提供可能、準備中→開発完了後に提供可能）。#829 の導出方針と同じ
- 権限はダッシュボードと同じ（チームメンバー＋ステークホルダー。それ以外は 403、Feature が存在しない場合は 400、チームが存在しない場合は 400）
- 集計は既存の FeatureDashboardQueryService.toEntry を再利用する

## Tidy First の扱い

- 既存ファイルの変更は、FeatureDashboardQueryService への Clock 注入とレポート生成メソッドの追加、Controller へのエンドポイント追加、画面へのボタン追加のみ。新規の振る舞いはメソッド追加で分離し、既存メソッドの振る舞いには手を入れない（整理は追加に先立つ形で最小限）

## 実装内容

### Backend

- FeatureDashboardQueryService に Clock を注入する（現在時刻は Clock 経由で取得するルール）。`generateProgressReport(featureId, actorEmployeeId)` を追加し CSV 文字列を返す。CSV は「項目,値」の2列とし、値にカンマ・引用符・改行を含む場合は引用符で囲み引用符を二重化する
- FeatureDashboardQueryController に `GET /api/v1/features/{featureId}/progress-report?actorEmployeeId=` を追加する。応答は text/csv（UTF-8、BOM付きバイト列）とし、Content-Disposition でファイル名 `feature-progress-report-<featureId>.csv` を指定する。エラーは既存の FeatureExceptionHandler（RFC 9457）に集約する
- Flyway マイグレーションはなし

### Frontend

- featureDashboardService に `downloadProgressReport(featureId, actorEmployeeId)` を追加する（responseType: 'blob'）
- FeatureDashboard の詳細パネルに「レポートを出力」ボタンを追加する。クリックで Blob を取得し、オブジェクトURL経由でダウンロードする。失敗時は詳細パネル内にエラーメッセージを表示する

## テストリスト

### Backend small（FeatureDashboardQueryServiceTest に追加）

- Featureが存在しメンバーがレポートを生成したとき、基本情報・開発進捗・価値実現・提供準備・依存関係・リリース見通しを含むCSVとなる
- Feature名にカンマと引用符が含まれるとき、CSVでは引用符で囲まれ引用符が二重化される
- 全Storyが完了し未解決の依存がないとき、リリース見通しは「提供可能」となる
- Storyが未完了のとき、リリース見通しは「開発完了後に提供可能」となる
- 権限のない従業員がレポートを生成したとき、BacklogItemPermissionDeniedExceptionとなる
- Featureが存在しないとき、IllegalArgumentExceptionとなる

### Backend medium（FeatureDashboardMediumTest に追加）

- 永続化したFeatureとStoryからレポートを生成したとき、集計値がCSVに含まれる

### Frontend（FeatureDashboard.test.tsx に追加）

- 詳細パネルで「レポートを出力」を押したとき、downloadProgressReportが選択中Featureと従業員IDで呼ばれ、ダウンロードが開始される
- レポート出力が失敗したとき、エラーメッセージが表示される
