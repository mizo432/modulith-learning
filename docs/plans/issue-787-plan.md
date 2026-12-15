# Issue #787 UC-AD-014 仮説検証結果を参照する 実装計画

## 対象

- UC-AD-014「仮説検証結果を参照する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-06 仮説検証の管理）
- 説明: 仮説検証の結果を確認する
- 関連アクター: ACT-01（従業員）、ACT-02（プロダクトオーナー）、ACT-05（トラッキング担当）
- 前置条件: 1. ログイン済みであること 2. 仮説検証（INF-AD-06）が存在すること
- 基本フロー: 1. 成功指標管理画面（SCR-025）にアクセスする → 2. 仮説検証の一覧を表示する → 3. 仮説検証を選ぶ → 4. 詳細を表示する → 5. 確認する
- 代替フロー・関連イベント: なし
- 後置条件: 仮説検証の詳細がユーザーに表示される
- 制約1: ログインユーザーは参照権限を持つ

## 前提

- 仕様: `spec787-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-014 仮説検証結果を参照する.md`
- BUC: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/02.外部環境/02.BUC/BUC-AD-06 仮説検証の管理.md`（アクティビティ2「仮説検証結果参照」の担当は ACT-02・ACT-04。制約2「仮説検証の記録は PO と開発者のみ」）
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-06 仮説検証_情報属性一覧.md`（状態は検証中・検証完了。INF-AD-01 リリース計画と多対1）
- UC 複合図: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/UC-AD-014 仮説検証結果を参照する/UC複合図.md`（SCR-025「プロダクトメトリクス」から呼ぶ。INF-AD-06 の操作は「参照」で、使う情報は仮説・期待結果・検証結果。イベントは「-」）
- テーブル `undecided_ag.hypothesis_verifications` は #786 のマイグレーション（`V20261218100000__add_hypothesis_verifications_table.sql`）にあり、参照に必要な列がそろっているため、マイグレーションは追加しない
- このワークツリーは #786（UC-AD-013）の上に積まれている。#786 の H1〜H8、#785 の V1〜V5 を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. T1: `spi/HypothesisVerification` のクラスの Javadoc が「仮説検証（INF-AD-06、UC-AD-013 記録）」と記録の UC だけに結び付けていたため、「仮説検証（INF-AD-06）。記録の規則は `record` に書く」にした
2. T2: `internal/HypothesisVerificationRepository` のクラスの Javadoc が `saveAndFlush` を持つ理由しか書いていなかったため、「各メソッドの用途はメソッドの Javadoc に書く」を加えた（参照用のメソッドを足す前の整理）
3. T3: `spi/HypothesisVerificationStatus` の Javadoc が「UC-AD-013 は検証中で作り…」と記録の UC の手順として書いていたため、「初期状態は検証中で、検証結果が入力されていれば検証完了へ遷移する（INF-AD-06 状態遷移、トリガーは UC-AD-013）」と情報の状態遷移として書き直した

いずれも Javadoc だけの変更。整理の間は新しいテスト 3 ファイルを作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'` が成功（559 件、失敗 0）することを確かめてから戻した（退避前と同じ内容であることを `cmp` で確かめた）。

## TDD

- テストを先に書き、`./gradlew :backend:compileTestJava` が本番の型・メソッドがないことだけを理由に失敗する（Red。エラー 24 件）ことを確かめた。足りなかったのは `HypothesisVerificationQueryController`、`HypothesisVerificationQueryService` の 2 引数のコンストラクタ・`findAll`・`getByReleasePlanIdAndId`、`HypothesisVerificationRepository.findAllByOrderByCreatedAtDescIdDesc`・`findByIdAndReleasePlanId`、`NotFoundExceptions.hypothesisVerificationOf`。Tidy First の後にも同じ 24 件であることを確かめた
- 実装後、small テスト（`./gradlew :backend:test`、5451 件、失敗 0）と、releaseManagement の medium テスト（`./gradlew :backend:mediumTest --tests 'undecided.agiloom.releaseManagement.*'`。`ViewHypothesisVerificationMediumTest` 10 件と `VerifyHypothesisMediumTest` 16 件を含む）が通ることを確かめた。この一括実行では `CheckUsageMediumTest` だけがコンテキスト起動時の JDBC 接続失敗（「接続試行は失敗しました」）で 16 件失敗したが、単独で再実行すると 16 件すべて通った
- 誤った実装を 3 つ同時に一時的に入れ、テストが失敗することを確かめた（確認後に元へ戻した）。入れた誤実装は、(A) 一覧を並び順のない `findAll` にする、(B) 詳細を `findById` だけで取得する、(C) 例外ハンドラーの `assignableTypes` から新しいコントローラーを外す、の 3 つ
  - small: サービスのテストで一覧の 2 件（A）と詳細の 2 件（B）、コントローラーテストで 404・400 の 4 件（C）が失敗
  - medium（`ViewHypothesisVerificationMediumTest`）: 10 件中 6 件が失敗。並び順のテスト（A）、別の計画の仮説検証を 404 にするテスト（B と C）、存在しない仮説検証・計画の 404 と数値でない ID の 400 の 4 件（C）
  - 3 つを同時に入れたため、medium の 404 の失敗のうち B だけによる失敗は単独では切り分けていない。B は small のサービスのテストで単独に検出されている

## RDRA 資料間の食い違いと解決

spec787-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、物理データモデルがテーブル構造・FK の正本、UC 本文が明示する必須性の正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| W1 | 参照できるアクターが、UC では ACT-01・02・05、BUC-AD-06 のアクティビティ2「仮説検証結果参照」では ACT-02・04 | UC の 3 アクターに許し、プロダクトでの役割で絞り込まない | UC 本文を正本とする（優先順位 3）。BUC 制約2「PO と開発者のみ」の対象は記録。`ReleasePlanningRoleCheck` は PO と開発者しか判定できず、ACT-01・ACT-05 を判定できない。#785 V1 と同じ |
| W2 | 画面が、UC 本文では「成功指標管理」、UC 複合図では SCR-025「プロダクトメトリクス」 | 画面は作らず、API だけを作る | 画面仕様は正本ではない（優先順位 4）。#785 V4、#786 H7 と同じ |
| W3 | 状態による絞り込み | 絞り込まず、検証中・検証完了の両方を返す | UC にも spec にも条件がない。#785 V5 と同じ |
| W4 | 検証方法・検証期間開始・検証期間終了（項目辞書では任意） | 返さない。列も追加しない | #786 H6 で列を作っておらず、書き込む UC もない。spec は Flyway を原則不要としている |

## 設計判断

- 一覧は `GET /api/v1/hypothesis-verifications` とし、全計画の仮説検証を返す。基本フロー2 に計画を選ぶ手順がないため（#779・#781・#785 と同じ）。AG-01 の仮説 API `/api/v1/hypotheses` とは衝突しない
- 詳細は `GET /api/v1/release-plans/{releasePlanId}/hypothesis-verifications/{hypothesisVerificationId}` とし、記録 API（POST）と同じ計画の下のパスにする。別の計画に属する仮説検証は `findByIdAndReleasePlanId` で存在しないものとして 404 にする
- 詳細では計画の存在を先に確かめ（`ReleasePlanLookup.getExisting`）、計画がない場合（"Release plan not found"）と仮説検証がない場合（"Hypothesis verification not found"）を 404 の文言で区別する。#785 の判定順に合わせた
- 一覧は作成日時の降順、同じ時刻なら ID の降順にし、毎回同じ順で返す（成功指標・デプロイ結果・リリース計画の一覧と同じ）
- 応答は既存の `HypothesisVerificationResponse` を使う。形を変えないため、POST の応答も変わらない
- GET は新しい `HypothesisVerificationQueryController` に置き、既存のコマンドコントローラーには加えない（`ArchitectureTest` の CQRS 規則）
- 参照サービスは `@Transactional(readOnly = true)` のままとし、`ReleasePlanningRoleCheck` もイベントの発行者も依存に加えない
- 既存の `findById` はコマンドコントローラーが応答の読み直しに使っているため残す
- ID は `RequestIds.of` で変換し、数値でない場合は 400 にする。例外ハンドラー `ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた

## 実装内容

- internal: `HypothesisVerificationQueryController` を追加（パッケージプライベート、GET だけ）。`HypothesisVerificationQueryService` に `ReleasePlanRepository` の依存と `findAll`・`getByReleasePlanIdAndId` を追加。`HypothesisVerificationRepository` に `findByIdAndReleasePlanId`・`findAllByOrderByCreatedAtDescIdDesc` を追加。`NotFoundExceptions` に `hypothesisVerificationOf` を追加。`ReleasePlanExceptionHandler` の `assignableTypes` に新しいコントローラーを加えた
- spi: Javadoc だけを直した（T1・T3）。振る舞いの変更はない
- Flyway: 変更なし

## 影響範囲

- releaseManagement モジュール内の追加と変更だけ。仮説検証の記録 API、リリース計画・リリースノート・デプロイ・利用状況・成功指標の API の振る舞いは変えていない
- AG-01 の仮説（クラス・テーブル・API）は変えていない
- 他事業領域の型・テーブルは参照しない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `HypothesisVerificationQueryServiceTest` | small | 一覧はリポジトリの順のまま返すこと、空の一覧、計画に属する仮説検証の取得、計画がないときは 404 で仮説検証を照会しないこと、仮説検証がないときは 404、2 つの 404 の文言の区別、既存の `findById` の維持。依存が 2 つのリポジトリだけであること |
| `HypothesisVerificationQueryControllerTest` | small | 一覧の順序と 2 つの状態、全項目（ID・作成者は文字列、未入力の検証結果は null、作成日時と更新日時）、空の配列、詳細（検証完了・検証中）、404（仮説検証・計画）、400（計画 ID・仮説検証 ID それぞれ） |
| `ViewHypothesisVerificationMediumTest` | medium | 実 DB での並び順と、状態・計画で絞り込まないこと、一覧と詳細の内容、PO・開発者のいないプロダクトでも参照できること、参照の前後で状態・version・更新日時が変わらず EVT-AD-009 も発行しないこと、別の計画の仮説検証は 404、仮説検証・計画がない場合の 404、数値でない ID の 400 |

## 未対応・確認事項

- 画面 SCR-025 と、基本フロー1・5 の画面操作は作らない（W2）
- 検証方法・検証期間は返さない（W4）
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
