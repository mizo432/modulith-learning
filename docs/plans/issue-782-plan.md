# Issue #782 UC-AD-009 利用状況を確認する 実装計画

## 対象

- UC-AD-009「利用状況を確認する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-04）
- 説明: 機能利用頻度、アクティブユーザー、アクセス傾向を把握する
- 関連アクター: ACT-02 プロダクトオーナー・ACT-05 トラッキング担当
- 外部システム: ES-07（分析システム）
- 前置条件: ログイン済みであること、ES-07 と連携していること
- 基本フロー: 1. 利用状況ダッシュボード（SCR-024）にアクセスする → 2.「利用状況を確認」ボタンをクリックする → 3. ES-07 から利用状況データを取得する → 4. 利用状況（INF-AD-04）を登録する → 5. 内容を確認する
- 代替フロー 3a: ES-07 への接続に失敗した場合、エラーメッセージを表示し、ユーザーは接続状況を確認して再試行する
- 後置条件: 利用状況（INF-AD-04）が登録される。EVT-AD-006「利用状況が確認された」が発行される（基本フローステップ4の完了後）
- 制約1: ES-07 との連携が必要。制約2: ES-07 への接続権限が必要

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-009 利用状況を確認する.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-04 利用状況_情報属性一覧.md`。必須は ID・機能名・測定期間開始・測定期間終了・作成日時。任意は利用頻度・アクティブユーザー数・アクセス傾向・平均利用時間（分）・更新日時。単一性・同一性は機能名＋測定期間。状態は測定中→完了で、どちらも UC-AD-009 がトリガー。桁数の定めはない
- EVT 属性一覧（正本ではない）: `EVT-AD-006 利用状況が確認された_イベント属性一覧.md`。usageId・機能名（最大 255）・測定期間開始/終了・利用頻度・アクティブユーザー数・アクセス傾向（最大 100）
- 物理データモデル（`docs/23 詳細設計書`）とステートマシン図に利用状況の定義はない
- 既存データ（リリース計画・リリースノート・デプロイ結果）に利用状況の元になる値はなく、集計では作れない。そのため新しいテーブル `undecided_ag.usages` を作る
- #776〜#781 の決定（参照系のパターン、ES-04 クライアント、RFC 9457）を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. T1: `DeployPipelineClientConfig` にあったタイムアウト（接続5秒・読み取り15秒）と通信ログ付きの RestClient の組み立てを、パッケージプライベートの `ExternalRestClients.create(baseUrl)` に抽出した。ES-07 のクライアントの設定でも同じものを使う
2. T2: モジュールの `package-info.java` の Javadoc「AD-01〜03 リリース計画・リリースノート・デプロイ」を、担う範囲（AG-06 成果適応の AD 系ユースケース）を表す文言にした
3. T3: `ReleasePlanExceptionHandler` のクラスの Javadoc を、対象の API を列挙せず `assignableTypes` を指す文言にした

テストを先に書いたため（新しいテストが未実装の型を参照し、テストのコンパイルが失敗する Red の状態）、整理の間は新しいテスト 10 ファイルを作業ツリーの外へ一時的に退避した。各整理の後に `./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` で既存の small テスト 323 件がすべて通ることを確かめ、T1 の後は ES-04 の配線を使う `./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.internal.ExecuteDeploy*'`（20 件）も通ることを確かめた。その後テストを元に戻し、テストのコンパイルが失敗すること（Red）を確かめてから実装した。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文の必須性 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| W1 | spec は「参照系ユースケース」と書くが、UC 本文は ES-07 からの取得、INF-AD-04 の登録、EVT-AD-006 の発行を求めている | 登録はコマンド API（POST）で行い、基本フロー5 の確認用にクエリ API（GET 一覧・詳細）も作る | UC 本文が明示する必須性が正本。spec 自身も「UC 上必要なら永続化を追加」としている |
| W2 | ES-07 の名前が UC では「分析システム」、BUC では「分析基盤」、ES 定義では「監視・ログ基盤」 | 同じ ES-07 として扱い、接続方式は ES 定義（API 連携・HTTPS・APIキー認証）に従う | ID が同じ |
| W3 | spec の「ReleasePlanningRoleCheck / ReleasePlanningPermissions の仕組みに合わせ、ACT-02／ACT-05 を満たす」と、BUC-AD-04 制約1「PO とトラッキング担当のみ」 | 役割による判定はしない。ログインの判定は API Gateway に任せる。操作者の ID も受け取らない | ACT-05 はアクター一覧に定義がなく、判定する実装もない。`ReleasePlanningRoleCheck` が判定できるのは PO と開発者だけで、INF-AD-04 にはプロダクト ID がないため判定対象のプロダクトも決まらない。判定を入れると ACT-05 が拒否されるので、UC のアクターの充足を優先する（#781 V2 と同じ判断） |
| W4 | 項目辞書に桁数の定めがない | 機能名は 255、アクセス傾向は 100 | EVT-AD-006 の制約に合わせた（#780 D4 と同じ考え方） |
| W5 | 測定中・完了の状態と ES-07 からの取得の対応 | 測定中で作成し、ES-07 から取得できたら完了へ遷移させてから保存する | 初期状態は項目辞書が正本。EVT-AD-006 のトリガーは「取得されたとき（利用状況測定完了）」。UC に測定が終わっていない場合のフローがない |
| W6 | 同じ機能・同じ期間を再び確認した場合 | ES-07 に問い合わせる前に 409 を返す | 単一性・同一性と、完了が終端状態であること（spec「終端状態は完全不変（409）」） |
| W7 | SCR-024 の名前が UC 複合図（改善アクション管理）と UC 本文（利用状況ダッシュボード）で異なる | 画面は作らず、backend の API だけを作る | 画面仕様は正本ではない（#780 D6 と同じ） |
| W8 | ES-07 の API が定義されていない | 汎用の契約を仮定する（下記） | #780 D8 の先例 |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| 確認の API | `POST /api/v1/usages`、本文 `{featureName, periodStart, periodEnd}`（日付は yyyy-MM-dd）。201 で登録した利用状況を返す | 基本フロー2〜5 と後置条件 |
| 参照の API | `GET /api/v1/usages`（全件、0 件なら `[]`）、`GET /api/v1/usages/{usageId}`（存在しなければ 404、数値でない ID は 400） | 基本フロー5。409 の後に既存の利用状況を探せる。CQRS の規則（ArchitectureTest）により POST と GET を別のコントローラーに置く |
| 並び順 | 作成日時の降順、同じ時刻なら ID の降順 | #776・#779・#781 の先例 |
| 処理の順序 | 入力の検証（400）→ 重複の判定（409）→ ES-07 から取得（失敗は 502）→ 完了へ遷移 → 保存 → EVT-AD-006 の発行 | 拒否した場合は ES-07 に問い合わせない。ES-07 が失敗したら何も登録しない（代替フロー3a） |
| 同時の確認 | 一意制約 `uk_usages_feature_period` に違反したら、サービスで `saveAndFlush` の `DataIntegrityViolationException` を捕捉し、利用状況用のメッセージ（`Usage already exists for the same feature and measurement period`）の 409 にする | 既存の DataIntegrityViolation ハンドラーのメッセージはリリース計画専用で、変えない |
| ES-07 の失敗 | `UsageAnalyticsException`（IAE・ISE を継承しない）を 502 にし、detail は再試行を促す利用者向けの文言にする。接続先や API キーは含めない | 代替フロー3a、#780 の先例 |
| ES-07 の不正な値 | 本文なし・負数・有限でない平均利用時間・100 文字を超えるアクセス傾向（空白以外の文字を含むもの）は、切り詰め・補正せず 502 にする。値の規則は `Usage.complete` だけが持ち、クライアントは値をそのまま返す。`CheckUsageCommandService` が `complete` の `IllegalArgumentException` だけを `UsageAnalyticsException` に包み直して 502 に分類する（利用者の入力を検証する `startMeasuring` の 400 は包まない）。空白だけのアクセス傾向は、ほかの任意の文字列項目と同じく未設定（null）として登録する | ES-07 の制約「取得されたデータは正確に記録する」。同じ規則をクライアントとエンティティに写さないため（レビュー指摘 RA-001） |
| 測定期間の順序 | 開始が終了より後なら 400 | 測定期間として成り立たない入力を拒否する（要求ソースに明記はなく、設計判断） |
| 役割の判定 | しない（W3） | ACT-02・ACT-05 を満たす |

### ES-07 について仮定した契約（W8）

- リクエスト: `GET /usages?featureName=…&periodStart=yyyy-MM-dd&periodEnd=yyyy-MM-dd`。API キーを `X-API-Key` ヘッダーで送る（キーが空なら送らない）
- 応答: `{usageCount, activeUserCount, accessTrend, averageUsageMinutes}`。すべて任意で、未知の項目は無視する
- 設定: `agiloom.usage-analytics.base-url`（既定 `http://localhost:8091`）、`agiloom.usage-analytics.api-key`（既定は空）
- 外部通信のタイムアウト: 接続5秒・読み取り15秒（`ExternalRestClients`）

## 実装内容

- spi（public）
  - 新規: `Usage`（エンティティ。`startMeasuring`・`complete`、定数 `FEATURE_NAME_MAX_LENGTH`・`ACCESS_TREND_MAX_LENGTH`・`STATUS_MAX_LENGTH`）、`UsageStatus`（MEASURING・COMPLETED）、`UsageChecked`（EVT-AD-006）
- internal（すべてパッケージプライベート）
  - 新規: `CheckUsageRequest`、`CheckUsageCommand`、`CheckUsageCommandService`、`UsageRepository`、`UsageQueryService`、`UsageResponse`、`UsageCommandController`、`UsageQueryController`、`UsageAnalyticsClient`、`UsageAnalyticsClientConfig`、`UsageAnalyticsResult`、`UsageAnalyticsException`、`ExternalRestClients`（Tidy T1）
  - 変更: `NotFoundExceptions`（`usage`）、`ReleasePlanExceptionHandler`（`assignableTypes` に 2 つのコントローラーを追加、`UsageAnalyticsException` を 502 にするハンドラーを追加、Tidy T3）、`DeployPipelineClientConfig`（Tidy T1）
- Flyway: `backend/src/main/resources/db/migration/ag/V20261216100000__add_usages_table.sql`

## 影響範囲

- 新しい API: `POST /api/v1/usages`、`GET /api/v1/usages`、`GET /api/v1/usages/{usageId}`
- 新しいイベント: `UsageChecked`（EVT-AD-006）
- DB: `undecided_ag.usages` を追加
- 変えない API: リリース計画・リリースノート・デプロイの API（既存の 409 のメッセージを含む）
- 他のモジュールへの新しい依存はない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `UsageStatusTest` | small | コード値とラベル |
| `UsageTest` | small | 初期状態が測定中、必須・桁数・期間の順序、任意項目の正規化、完了への遷移と更新日時、完了からの遷移の拒否（状態の判定が先で、項目が変わらない）、負数・有限でない値の拒否 |
| `UsageAnalyticsClientTest` | small | リクエストの URL・クエリ（エンコード）、API キーのヘッダーの有無、変換、非 2xx・接続失敗・本文なしの例外化、例外メッセージに API キーを含めないこと |
| `CheckUsageCommandServiceTest` | small | ES-07 への問い合わせ、保存とイベント（保存の後に 1 回）、重複のときに ES-07 を呼ばないこと、一意制約違反の 409 への変換、ES-07 の失敗で保存も発行もしないこと、ES-07 の不正な値（負数・NaN・無限大・桁超過）を 502 用の例外にして保存も発行もしないこと、境界値と空白だけのアクセス傾向、入力の検証 |
| `UsageCommandControllerTest`・`UsageQueryControllerTest` | small | 201・200・`[]`・400・404・409・502 の problem+json、ID が文字列 |
| `UsageMigrationTest` | small | バージョン、列の型と NOT NULL、CHECK、一意制約、version、桁と定数の一致 |
| `CheckUsageMediumTest` | medium | ES-07 はスタブ。DB の行、イベント、重複の 409、期間が違えば登録できること、400、操作者なしで 201、ES-07 の不正な値で 502（行もイベントもない） |
| `CheckUsageAnalyticsFailureMediumTest` | medium | 到達できない ES-07 で 502、登録なし、応答に内部情報を含まない、再試行も 502 |
| `ViewUsageMediumTest` | medium | 一覧の順序と内容、詳細、404、400、参照の前後で行が変わらないこと |

アサーションは AssertJ だけを使う。検証コマンドは `./gradlew :backend:test` と `./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*'`。

## 未対応・確認事項

- SCR-024 の画面（frontend）は作っていない（W7）
- BUC-AD-04 制約1（PO とトラッキング担当のみ）は強制していない。ACT-05 の判定方法が決まったら権限判定を追加する必要がある（W3）
- ES-07 の実際の API（パス、パラメーター、応答、API キーのヘッダー名）は仮定した（W8）。実際の製品が決まったら合わせる必要がある
- INF-AD-05（成功指標）との関連は、別のユースケースの情報でテーブルもないため扱っていない
- api-gateway は `/api/v1/**` を通していない（既存のリリース管理 API すべてに共通する未対応事項）
- 同時の確認による一意制約違反の 409 への変換は small テストで確かめた。medium テストは `@Transactional` で動き、PostgreSQL で制約に違反するとトランザクションが中断されるため、実 DB では確かめていない
