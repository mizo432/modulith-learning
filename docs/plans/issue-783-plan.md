# Issue #783 UC-AD-010 成功指標を定義する 実装計画

## 対象

- UC-AD-010「成功指標を定義する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-05 成功指標の管理）
- 説明: 目標値、測定方法、頻度を設定する
- 関連アクター: ACT-02（プロダクトオーナー）。BUC-AD-05 制約2 により、成功指標を定義・更新できるのは PO だけ
- 前置条件: ログイン済みであること
- 基本フロー: 1. 成功指標管理画面（SCR-025）にアクセスする → 2.「成功指標を定義」を押す → 3. 目標値・測定方法・頻度を入力する → 4. 保存する → 5. 成功指標（INF-AD-05）を登録する → 6. 登録完了メッセージを表示する
- 代替フロー 3a: 必須項目が未入力の場合はエラーメッセージを表示し、利用者が修正して再試行する
- 後置条件: 成功指標（INF-AD-05）が登録され、EVT-AD-007「成功指標が定義された」が発行される（基本フロー5の完了後）
- 制約1: 目標値・測定方法は必須。制約2: 目標値は正の整数
- BUC-AD-05 制約1: 目標値・測定方法・頻度は必須。制約2: 定義・更新は PO のみ

## 前提

- 仕様: `spec783-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-010 成功指標を定義する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-05 成功指標の管理.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-05 成功指標_情報属性一覧.md`
- イベント: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.イベント/EVT-AD-007 成功指標が定義された_イベント属性一覧.md`（正本ではない）
- 物理データモデル（`2_RDRASpec/物理データモデル.md`、`docs/23 詳細設計書/AG_アジルーム/01 データベース設計/`）に INF-AD-05 の定義はない。`2_RDRASpec/物理データモデル.md` の `success_metric` は AG-01 の成功指標（INF-DIS-09、Product Goal 配下）で、別の情報
- AG-06 成果適応のステートマシン図に成功指標の状態はない
- #774〜#781（リリース計画・リリースノート・デプロイ）の決定を引き継ぐ（`docs/plans/issue-774-plan.md`〜`docs/plans/issue-781-plan.md`）
- spec が手本に挙げる Usage（#782）は、この作業ツリーにはない（別ブランチ）。同じ構成の ReleasePlan／ReleaseNote／DeployResult を手本にした

### AG-06 の 2 系統の確認（spec「着手時の確認」）

- AG-06 には `AG-06 成果適応`（UC-AD／LR／SR 系）と `AG-06 成果計測・フィードバック適応`（UC-MF 系）の 2 系統の定義がある
- UC-AD-010・BUC-AD-05・INF-AD-05・EVT-AD-007 は、すべて `AG-06 成果適応` の配下にある
- `AG-06 成果計測・フィードバック適応` のユースケース（UC-MF-001〜018 の 18 件）に成功指標の定義はない（同系統の配下に「成功指標」という語を含むファイルはない）。そこにある成果指標（INF-MF-07）は別の情報
- 以上から、UC-AD-010 の正本は `AG-06 成果適応` の系統とした

## Tidy First（振る舞いを変えない整理）

1. T1: `releaseManagement/package-info.java` のモジュールの説明が「AD-01〜03 リリース計画・リリースノート・デプロイ」と範囲を列挙していたため、「AG-06 成果適応の AD 系 UC。リリース計画を起点に、それに関連付く情報を扱う」にした
2. T2: `ReleasePlanExceptionHandler` のクラスの Javadoc が対象の API を UC で列挙していたため、`assignableTypes` に挙げたコントローラーを指す文言にした
3. T3: `ReleasePlanningRoleCheck` と `ReleasePlanningRoleCheckImpl` の Javadoc が UC を列挙していたため、役割（PO・開発者）を判定するポートであること、操作ごとの要件は各メソッドと呼び出し側に書くことを示す文言にした

いずれも Javadoc だけの変更。整理の間は新しいテストを作業ツリーの外へ退避し、`ReleasePlanningRoleCheckImplTest` を HEAD の内容に戻して、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*' --tests 'undecided.agiloom.productDiscovery.internal.ReleasePlanningRoleCheckImplTest'` が通ること（343 件、失敗 0）を確かめてから、新しいテストを戻した。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型・メソッドがないことだけを理由に失敗する（Red）ことを確かめた
- 実装後、新しい small テスト 76 件を含む対象のテストが通ることを確かめた

## RDRA 資料間の食い違いと解決

spec783-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| R1 | 目標値の型が、項目辞書では Double、UC 制約2 では正の整数 | 正の整数（1 以上）。列は `BIGINT` で `CHECK (target_value > 0)` | UC 本文が明示した制約を優先する。項目辞書が正本なのはフィールド長と初期状態 |
| R2 | 頻度の必須性（UC 制約1 は目標値・測定方法だけを挙げる） | 必須 | BUC-AD-05 制約1 と項目辞書が必須としている。UC は任意とは書いておらず、基本フロー3 の入力項目に頻度を含む |
| R3 | 指標名と単位は UC の入力にないが、項目辞書では必須 | 必須 | 項目辞書が必須とし、UC はこれに反していない。指標名は同一性の基準でもある |
| R4 | 桁数（項目辞書に定めがない） | 指標名 255、測定方法 500、単位 100 | EVT-AD-007 の制約に合わせた（#780 D4 と同じ考え方） |
| R5 | 測定頻度の型（項目辞書では Enum。日次・週次・月次など） | カテゴリーのコード値（`^[A-Z_]+$`、最大 50 文字）。CHECK 制約は付けない | 処理の分岐に使わない値集合はカテゴリー（ADR-004。ADR-004 は「成功指標の更新頻度」を例に挙げている）。AG-01 の先例（`SuccessMetricInputs`）と同じ検証 |
| R6 | 同一性（指標名が同じなら同じ成功指標）の範囲 | 計画ごとに一意（`uk_release_success_metrics_plan_name UNIQUE (release_plan_id, name)`）。重複は 409 | INF-AD-01 と多対1。全体で一意にすると、次のリリースで同じ指標を定義できなくなる |
| R7 | 画面 SCR-025 の名前が、UC 本文（成功指標管理）と UC 複合図（プロダクトメトリクス）で食い違う | 画面は作らず、API だけを作る | 画面仕様は正本ではなく、spec の対象はバックエンド |
| R8 | 任意の属性（現状値・対象期間開始・対象期間終了）と、INF-AD-04 利用状況との関連 | 作らない | UC-AD-010 の入力にない。現状値は測定（UC-AD-011）の範囲。Usage はこの作業ツリーにない |
| R9 | 状態の英語コード | `DEFINED`・`MEASURING`・`ACHIEVED`・`NOT_ACHIEVED`。CHECK で 4 値に固定 | ADR-003。初期状態（定義済）は項目辞書の状態遷移に従う |
| R10 | 作成者の型（EVT-AD-007 では String 255） | `created_by BIGINT`（従業員の Snowflake ID） | #774 D8・#780 D5 と同じ。EVT 属性一覧は正本ではない |
| R11 | 更新日時（項目辞書では任意） | `NOT NULL`。登録時は作成日時と同じ値 | 既存のリリース管理の 3 テーブルと同じ扱い |
| R12 | 前置条件はログインだけだが、INF-AD-05 は 1 つのリリース計画に対応する（多対1） | 対象のリリース計画をパスで指定し、存在しなければ 404 | PO の判定に必要なプロダクトは計画からしか得られない。spec「存在しない対象→404」 |

## 設計判断

- AG-01 に同名の成功指標（`productDiscovery.spi.SuccessMetric`、`undecided_ag.success_metrics`、`/api/v1/success-metrics`）があるため、クラス名は `ReleaseSuccessMetric…`、テーブルは `release_success_metrics` にした。JPA のエンティティ名・Spring の Bean 名・テーブル名・URL の衝突を避けるため
- API は `POST /api/v1/release-plans/{releasePlanId}/success-metrics` とし、201 で定義済の成功指標を返す。本文は `{actorEmployeeId, name, targetValue, measurementMethod, measurementFrequency, unit}`。応答の ID は文字列、目標値は数値
- 目標値は Request で `BigDecimal` として受け取り、`@NotNull @Positive @Digits(integer = 15, fraction = 0)` で検証してから `longValueExact()` で変換する。`Long` で受けると小数が暗黙に丸められるおそれがあるため。上限 15 桁は JSON の数値として JavaScript で正確に扱える範囲（2^53 未満）に収めるための設計判断で、定数 `ReleaseSuccessMetric.TARGET_VALUE_MAX_DIGITS` を正とする（ADR-002）。エンティティでも 1 未満を拒否する
- 処理の順序は 入力の検証（400）→ 計画の存在（404）→ PO の判定（403）→ 同じ指標名の有無（409）→ `ReleaseSuccessMetric.define`（定義済）→ `saveAndFlush`（同時の定義による一意制約違反は 409）→ EVT-AD-007 の発行。#777 の先例に合わせ、権限のない操作者に同じ指標名の有無を明かさない
- PO の判定は、既存の `isProductOwnerOrDeveloper` が開発者も許すため使わず、ポートに `isProductOwner` を追加した。実装は既存の `anyTeamMatches` と `ScrumTeam.isProductOwner` を使い、依存の向き（productDiscovery → releaseManagement.spi）は変えていない
- 409 の文言は成功指標用（"Success metric already exists: release plan N, name X"）にした。既存の `DataIntegrityViolationException` のハンドラー（リリース計画用の固定文言）は変えず、サービスで一意制約違反を `IllegalStateException` に変換する
- 区分値・桁数は `ReleaseSuccessMetric` と `ReleaseSuccessMetricStatus` の定数を正とし、検証・`@Column(length)`・テストが参照する（ADR-002・ADR-003）

## 実装内容

- spi: `ReleaseSuccessMetric`（Entity）、`ReleaseSuccessMetricStatus`、`ReleaseSuccessMetricDefined`（EVT-AD-007）を追加。`ReleasePlanningRoleCheck` に `isProductOwner` を追加
- internal: `DefineReleaseSuccessMetricRequest`・`DefineReleaseSuccessMetricCommand`・`DefineReleaseSuccessMetricCommandService`・`ReleaseSuccessMetricRepository`・`ReleaseSuccessMetricQueryService`・`ReleaseSuccessMetricResponse`・`ReleaseSuccessMetricCommandController` を追加（すべてパッケージプライベート）。`ReleasePlanningPermissions` に `requireProductOwner` を追加。`ReleasePlanExceptionHandler` の対象に `ReleaseSuccessMetricCommandController` を加えた
- productDiscovery: `ReleasePlanningRoleCheckImpl` に `isProductOwner` を実装
- Flyway: `backend/src/main/resources/db/migration/ag/V20261217100000__add_release_success_metrics_table.sql`（`undecided_ag.release_success_metrics`。releases への FK、目標値と状態の CHECK 制約、計画と指標名の一意制約、楽観ロックの version 列）

## 影響範囲

- releaseManagement モジュール内の追加と、ポートへのメソッドの追加（実装は productDiscovery）。既存のリリース計画・リリースノート・デプロイの API の振る舞いは変えていない
- AG-01 の成功指標（クラス・テーブル・API）は変えていない
- 他事業領域の型・テーブルは参照しない。FK は同じスキーマの releases だけに張る

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ReleaseSuccessMetricStatusTest` | small | コード値・ラベル・状態列の桁 |
| `ReleaseSuccessMetricTest` | small | 定義（初期状態定義済）、必須、正の整数、桁、測定頻度の形式、null |
| `DefineReleaseSuccessMetricCommandServiceTest` | small | 保存内容、PO だけに許す、判定の順序、保存の後に 1 回だけ発行、一意制約違反の変換 |
| `ReleaseSuccessMetricCommandControllerTest` | small | 201・400（必須・目標値・桁・形式・ID・本文）・404・403・409 |
| `ReleaseSuccessMetricMigrationTest` | small | マイグレーションスクリプトのバージョン・列・CHECK・FK・一意制約、範囲外の列がないこと、AG-01 に触れないこと |
| `ReleasePlanningRoleCheckImplTest`（追記） | small | `isProductOwner` |
| `DefineReleaseSuccessMetricMediumTest` | medium | API から DB の行・イベントの受信まで。権限・404・400・409 で何も起きないこと、計画ごとの一意性 |

## 未対応・確認事項

- 画面 SCR-025 と登録完了メッセージ（基本フロー1・2・6）は作らない（R7）
- 現状値・対象期間、利用状況（INF-AD-04）との関連は作らない（R8）。#782（Usage）の着地後に必要なら別途扱う
- 状態遷移（測定中・達成・未達成）は UC-AD-011 以降の範囲
- 成功指標の参照（UC-AD-012）は別の Issue
- #782 を後でマージするときは、`ReleasePlanExceptionHandler`（`assignableTypes`・Javadoc）と `releaseManagement/package-info.java` の競合の解消が要る見込み
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
