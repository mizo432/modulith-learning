# Issue #829 実装計画：UC-BL-026 Featureダッシュボードを表示する

## 前提・設計判断

- 集計は読み取り時に計算する（INF-BL-22 は集計情報。Feature の進捗計算（FeatureQueryService.calculateProgress）と同じ方式で永続化しない）
- 権限はチームメンバー＋ステークホルダー（アクター ACT-02〜ACT-05）。それ以外は403（BacklogItemPermissionDeniedException）、チームが存在しない場合は400
- 開発進捗は Feature 配下のバックログ項目の状態集計（完了=DONE、進行中=IN_PROGRESS、未着手=その他）
- 価値の実現状況：Feature Goal の実体はコードベースに存在しないため、Feature の状態から導出する（PLANNED→未実現、IN_PROGRESS→実現中、DONE→実現済み）。価値実現スコア（INF-BL-22で任意）は null とする
- 依存関係は #825 の項目関連付け（INF-BL-07）のうち種別=依存で、関連元が Feature 配下の項目であるものを数える。未解決は関連先の項目が DONE でないもの
- 提供準備状況：全Story完了かつ未解決依存なし→「提供準備完了」、全Story完了だが未解決依存あり→「依存関係の解決待ち」、それ以外→「準備中」。提供準備スコアは null とする
- SCR-012 のフィルタ・ソート・レポート出力・依存関係図は UC-BL-027〜029 側の範囲として本Issueでは扱わない。詳細パネルは集計の内訳表示までとする
- Tidy First：新規ファイル中心のため既存コードの整理は行わず、既存ファイルの変更は FeatureExceptionHandler の assignableTypes 追加、App.tsx のルート追加、FeatureList への導線追加のみとする

## テストリスト

### バックエンド small（FeatureDashboardQueryServiceTest）

1. チームメンバーがダッシュボードを取得したとき、FeatureごとのStory総数・完了数・進行中数・未着手数が返る
2. ステークホルダーがダッシュボードを取得したとき、集計が返る
3. メンバーでもステークホルダーでもない従業員が取得したとき、権限例外が発生する
4. 存在しないチームのダッシュボードを取得したとき、IllegalArgumentExceptionが発生する
5. 価値の実現状況は、Featureの状態が計画済みのとき「未実現」、進行中のとき「実現中」、完了のとき「実現済み」となる
6. 依存関係は種別が依存の関連付けだけが数えられ、関連先が完了していないものが未解決として数えられる
7. 全Storyが完了し未解決の依存がないとき、提供準備状況は「提供準備完了」となる
8. 全Storyが完了し未解決の依存があるとき、提供準備状況は「依存関係の解決待ち」となる
9. 未完了のStoryがあるとき、提供準備状況は「準備中」となる
10. 概要として状態別のFeature数（計画済み・進行中・完了）が返る
11. Featureが登録されていないとき、空のダッシュボードが返る

### バックエンド medium（FeatureDashboardMediumTest）

1. 永続化したFeature・バックログ項目・関連付けから、ダッシュボードの集計が取得できる
2. 権限のない従業員が取得したとき、権限例外が発生する

### フロントエンド（FeatureDashboard.test.tsx）

1. 概要パネルにFeature総数と状態別カウントが表示される
2. Featureカードに開発進捗・価値の実現状況・提供準備状況が区別して表示される
3. Featureカードを選択したとき、詳細パネルに内訳が表示される
4. Featureが0件のとき、Featureが登録されていない旨が表示される

## 実装ファイル

### バックエンド（requirementBacklog/internal）

- FeatureDashboardQueryService.java（集計サービス。データは record で返す）
- FeatureDashboardResponse.java / FeatureDashboardEntryResponse.java（API応答）
- FeatureDashboardQueryController.java（GET /api/v1/features/dashboard）
- FeatureExceptionHandler.java の assignableTypes に FeatureDashboardQueryController を追加

### フロントエンド

- src/services/featureDashboardService.ts
- src/pages/products/FeatureDashboard.tsx（SCR-012）
- src/App.tsx にルート追加（/products/:productId/scrum-teams/:scrumTeamId/feature-dashboard）
- FeatureList にダッシュボードへの導線を追加

## 見込み時間

約3時間（2026-12-02 22:09 開始、〜25:10）
