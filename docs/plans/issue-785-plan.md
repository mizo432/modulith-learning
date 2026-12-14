# Issue #785 UC-AD-012 成功指標を参照する 実装計画

## 対象

- UC-AD-012「成功指標を参照する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-05 成功指標の管理）
- 説明: 成功指標の現状値・目標値・推移を確認する
- 関連アクター: ACT-01（従業員）、ACT-02（プロダクトオーナー）、ACT-05（トラッキング担当）
- 前置条件: 1. ログイン済みであること 2. 成功指標（INF-AD-05）が存在すること
- 基本フロー: 1. 成功指標管理画面にアクセスする → 2. 成功指標の一覧を表示する → 3. 指標を選ぶ → 4. 詳細と推移を表示する → 5. 確認する
- 代替フロー・関連イベント: なし
- 制約1: ログインユーザーは参照権限を持つ

## 前提

- 仕様: `spec785-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-012 成功指標を参照する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-05 成功指標の管理.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-05 成功指標_情報属性一覧.md`
- UC 複合図: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/UC-AD-012 成功指標を参照する/UC複合図.md`（INF-AD-05 の操作は「参照」、イベントは「-」）
- 画面: `SCR-025 プロダクトメトリクス`（関連 UC は UC-LR 系で、UC 本文の「成功指標管理画面」と食い違う。画面仕様は正本ではない）
- テーブル `undecided_ag.release_success_metrics` は #783 のマイグレーション（`V20261217100000__add_release_success_metrics_table.sql`）にあり、参照に必要な列がそろっているため、マイグレーションは追加しない
- このワークツリーは #784（UC-AD-011）の上に積まれている。#783 の R1〜R12、#784 の U1〜U6 を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. T1: `ReleaseSuccessMetricQueryService` のクラスの Javadoc が「成功指標のコマンド API が保存した指標を読み直して応答にするために使う」と 1 つの用途に限っていたため、「各メソッドの用途はメソッドの Javadoc に書く」にし、用途の説明を `findById` の Javadoc へ移した
2. T2: `ReleaseSuccessMetricResponse` のクラスの Javadoc が「成功指標のコマンド API の応答」としていたため、「成功指標（INF-AD-05）の API の応答」にした
3. T3: `ReleaseSuccessMetricRepository.findByIdAndReleasePlanId` の Javadoc が根拠を「UC-AD-011 前置条件2」だけにしていたため、「計画の下のパスで指定された指標を特定するため、別の計画に属する指標は返さない」と用途に依存しない説明にした

いずれも Javadoc だけの変更。整理の間は新しいテスト 3 ファイルを作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が BUILD SUCCESSFUL（501 件、失敗 0）になることを確かめてから戻した（退避前と同じ内容であることを `cmp` で確かめた）。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型・メソッドがないことだけを理由に失敗する（Red。エラー 15 件）ことを確かめた。足りなかったのは `ReleaseSuccessMetricQueryController`、`ReleaseSuccessMetricQueryService` の 2 引数のコンストラクタ・`findAll`・`getByReleasePlanIdAndId`、`ReleaseSuccessMetricRepository.findAllByOrderByCreatedAtDescIdDesc`
- 実装後、small テスト（`./gradlew :backend:test`、5379 件、失敗 0）と、medium テスト（`ViewReleaseSuccessMetricMediumTest` 9 件、`DefineReleaseSuccessMetricMediumTest` 15 件、`UpdateReleaseSuccessMetricMediumTest` 19 件、`ViewDeployResultMediumTest` 7 件）が通ることを確かめた
- 誤った実装を一時的に入れ、テストが失敗することも確かめた（確認後に元へ戻した）
  - 一覧を並び順のない `findAll` にする → 並び順の medium テストが失敗
  - 詳細を `findById` だけで取得する → 別の計画の指標を 404 にする medium テストが失敗
  - 例外ハンドラーの `assignableTypes` から新しいコントローラーを外す → コントローラーテストの 404・400 の 4 件が失敗

## RDRA 資料間の食い違いと解決

spec785-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| V1 | 参照できるアクターが、UC では ACT-01・02・05、BUC-AD-05 のアクティビティ3「成功指標参照」では ACT-02 だけ | 3 アクターすべてに許し、プロダクトでの役割で絞り込まない | UC 本文を正本とする。BUC 制約2「PO のみ」の対象は定義・更新。`ReleasePlanningRoleCheck` は PO と開発者しか判定できず、ACT-01・ACT-05 を判定できない。#779・#781 の先例と同じ |
| V2 | 「推移」が UC の説明と基本フロー4 にあるが、INF-AD-05 に時系列の属性がなく、測定値を記録する UC もない | 時系列は作らない。推移として返すのは、INF-AD-05 が持つ状態・作成日時・更新日時 | 項目の正本は項目辞書（優先順位 1）。spec は参照側の差分だけを実装し、Flyway は原則不要とする。EVT-AD-007・008 には受信側がないため、イベント発行ログから履歴を組み立てることもできない |
| V3 | 現状値（INF-AD-05、Double・任意） | 返さない。列も追加しない | 書き込む UC がない（UC-AD-010・011 の入力にない、#783 R8）。列を足しても常に null になる |
| V4 | 画面 SCR-025 | 作らない。API だけを作る | 画面仕様は正本ではない。#783 R7・#781 V4 と同じ |
| V5 | 状態による絞り込み | 絞り込まず、4 つの状態すべてを返す | UC にも spec にも条件がない。#781 V5 と同じ |

## 設計判断

- 一覧は `GET /api/v1/release-success-metrics` とし、全計画の成功指標を返す。基本フロー2 に計画を選ぶ手順がないため（#779 の `/api/v1/release-notes`、#781 の `/api/v1/deploy-results` と同じ）。`/api/v1/success-metrics` は AG-01 が使っているため避け、パス名はクラス名・テーブル名に合わせた
- 詳細は `GET /api/v1/release-plans/{releasePlanId}/success-metrics/{successMetricId}` とし、更新 API（PUT）と同じパスにする。別の計画に属する指標は、#784 と同じく `findByIdAndReleasePlanId` で存在しないものとして 404 にする
- 詳細では計画の存在を先に確かめ（`ReleasePlanLookup.getExisting`）、計画がない場合（"Release plan not found"）と指標がない場合（"Success metric not found"）を 404 の文言で区別する。`ReleaseNoteQueryService` と更新サービスの判定順に合わせた
- 一覧は作成日時の降順、同じ時刻なら ID の降順にし、毎回同じ順で返す（デプロイ結果・リリース計画の一覧と同じ）
- 応答は既存の `ReleaseSuccessMetricResponse` を使う。形を変えないため、POST・PUT の応答も変わらない
- GET は新しい `ReleaseSuccessMetricQueryController` に置き、既存のコマンドコントローラーには加えない（`ArchitectureTest` の CQRS 規則）
- 参照サービスは `@Transactional(readOnly = true)` のままとし、`ReleasePlanningRoleCheck` もイベントの発行者も依存に加えない
- 既存の `findById` はコマンドコントローラーが応答の読み直しに使っているため残す
- ID は `RequestIds.of` で変換し、数値でない場合は 400 にする。例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた

## 実装内容

- internal: `ReleaseSuccessMetricQueryController` を追加（パッケージプライベート、GET だけ）。`ReleaseSuccessMetricQueryService` に `ReleasePlanRepository` の依存と `findAll`・`getByReleasePlanIdAndId` を追加。`ReleaseSuccessMetricRepository` に `findAllByOrderByCreatedAtDescIdDesc` を追加。`ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加え、404 の Javadoc に UC-AD-012 を書き足した。`ReleaseSuccessMetricResponse` は Javadoc だけを直した（T2）
- spi・Flyway: 変更なし

## 影響範囲

- releaseManagement モジュール内の追加と変更だけ。成功指標の定義・更新 API、リリース計画・リリースノート・デプロイ・利用状況の API の振る舞いは変えていない
- AG-01 の成功指標（クラス・テーブル・API）は変えていない
- 他事業領域の型・テーブルは参照しない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ReleaseSuccessMetricQueryServiceTest` | small | 一覧はリポジトリの順のまま返すこと、空の一覧、計画に属する指標の取得、計画がないときは 404 で指標を照会しないこと、指標がないときは 404、既存の `findById` の維持。依存が 2 つのリポジトリだけであること |
| `ReleaseSuccessMetricQueryControllerTest` | small | 一覧の順序と 4 つの状態、全項目（ID・作成者は文字列、目標値は数値、作成日時と更新日時）、空の配列、詳細の全項目、404（指標・計画）、400（計画 ID・指標 ID それぞれ） |
| `ViewReleaseSuccessMetricMediumTest` | medium | 実 DB での並び順と、状態・計画で絞り込まないこと、一覧と詳細の内容、PO・開発者のいないプロダクトでも参照できること、参照の前後で状態・version・更新日時が変わらずイベントも発行しないこと、別の計画の指標は 404、指標・計画がない場合の 404、数値でない ID の 400 |

## 未対応・確認事項

- 画面 SCR-025 と、基本フロー1・5 の画面操作は作らない（V4）
- 推移の時系列と現状値は作らない（V2・V3）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
