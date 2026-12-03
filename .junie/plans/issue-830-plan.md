# Issue #830 UC-BL-027 Featureダッシュボードをフィルタリングする 実装計画

## 概要

UC-BL-027「Featureダッシュボードをフィルタリングする」を実装する。#829（UC-BL-026）で実装した
Featureダッシュボード（SCR-012）に、状態と期間による絞り込みを追加する。

## UC定義の確認結果

- 基本フロー: フィルタ条件入力 → 条件に一致するFeatureを絞り込む → 絞り込んだFeatureの集計情報を更新して表示
- フィルタ条件（UC記載）: 状態（7値）、優先順位、担当者、期間
- アクター: ACT-02〜ACT-05（#829と同じ参照権限）
- 関連情報: INF-BL-01、INF-BL-10（優先度）、INF-BL-11（状態）

## 設計前提（#829の前提を踏襲。PR本文にも明記する）

- フィルタはFeature実体に項目があるものだけを対象とする
  - 状態: FeatureStatus の3値（PLANNED／IN_PROGRESS／DONE）。SCR-012・UC記載の7値状態は実体がないため従わない
  - 期間: Feature.updatedAt の日付範囲（含む）
  - 優先順位・担当者: Feature実体に項目がないため本Issueでは対象外（#829で明記した実体なし項目と同じ扱い）
- 集計情報（総数・状態別カウント）は絞り込み後のFeature集合で再計算する（基本フロー3）
- 期間の開始日が終了日より後の場合は 400（IllegalArgumentException）
- 権限チェックは #829 と同じ（チームメンバー＋ステークホルダー、それ以外は403、チーム不存在は400）

## Tidy First

新規ファイルは作らず、既存のダッシュボード関連ファイル（QueryService／QueryController／FEサービス／FE画面）
への最小限の拡張とする。既存ファイルの整理は、拡張に直接関係する範囲（フィルタ適用箇所の抽出）に限る。

## バックエンド

- `FeatureDashboardQueryService` にフィルタ条件のレコード `FeatureDashboardFilter(status, updatedFrom, updatedTo)` を追加
  - `status`: FeatureStatus（任意）
  - `updatedFrom`／`updatedTo`: LocalDate（任意）。Feature.updatedAt の日付が範囲内（含む）であること
  - `none()` ファクトリで未指定を表す
- `getDashboard(scrumTeamId, actorEmployeeId, filter)` を追加し、既存の2引数版は `none()` で委譲（既存テスト互換）
- 検証順: チーム存在 → 権限 → 期間の前後関係（from > to は IllegalArgumentException）→ 絞り込み → 集計
- `FeatureDashboardQueryController` に任意パラメータを追加
  - `status`: FeatureStatus（Springの列挙型変換。不正値は400）
  - `updatedFrom`／`updatedTo`: `@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)` の LocalDate
- Flywayマイグレーションは不要（スキーマ変更なし）

## フロントエンド

- `featureDashboardService.getDashboard` に任意の第3引数 `filter` を追加し、設定された項目だけをクエリパラメータに含める
- `FeatureDashboard` 画面（SCR-012）にフィルタパネルを追加
  - 状態セレクト（すべて／計画済み／進行中／完了）
  - 期間の開始日・終了日（date入力）
  - 「絞り込む」ボタンで適用、「クリア」ボタンで条件と結果を初期状態に戻す
  - 適用したフィルタで再取得し、概要パネルとFeature一覧を更新する

## テストリスト

### バックエンド small（FeatureDashboardQueryServiceTest に追加）

1. 状態フィルタを指定したとき、一致する状態のFeatureだけが返る
2. 状態フィルタを指定したとき、総数と状態別カウントが絞り込み後の集合で返る
3. 期間の開始日を指定したとき、updatedAtが開始日以降のFeatureだけが返る
4. 期間の終了日を指定したとき、updatedAtが終了日以前のFeatureだけが返る
5. 期間の開始日と終了日を指定したとき、範囲内のFeatureだけが返る
6. 状態と期間を組み合わせたとき、両方に一致するFeatureだけが返る
7. フィルタ未指定のとき、全Featureが返る
8. 期間の開始日が終了日より後のとき、IllegalArgumentExceptionが発生する
9. フィルタに一致するFeatureがないとき、空の一覧と総数0が返る

### バックエンド medium（FeatureDashboardMediumTest に追加）

1. 状態フィルタを指定したとき、DB上の一致するFeatureだけが返る

### フロントエンド（FeatureDashboard.test.tsx に追加）

1. フィルタパネル（状態セレクトと期間入力）が表示される
2. 状態を選んで「絞り込む」を押したとき、その状態でサービスが呼ばれ結果が表示される
3. 期間を入力して「絞り込む」を押したとき、開始日と終了日がサービスへ渡る
4. 「クリア」を押したとき、フィルタなしでサービスが呼ばれ条件入力が初期化される

## 検証

- バックエンド: 対象smallテスト → mediumテスト → 全体small（`--no-build-cache`、XML集計）
- フロントエンド: 対象テスト → `CI=true ./gradlew :frontend:npmBuild`
- `frontend/package-lock.json` の差分はコミット前に戻す
