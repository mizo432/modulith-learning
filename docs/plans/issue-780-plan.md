# Issue #780 UC-AD-007 デプロイを実行する 実装計画

## 対象

- UC-AD-007「デプロイを実行する」（RDRA: AG-06 成果適応の AD 系、BUC-AD-03 デプロイの管理）
- 説明: 環境、バージョン、ロールバック手順を定義してデプロイする
- 関連アクター: ACT-04（開発チーム）。BUC-AD-03 制約2 により、デプロイを実行できるのは開発者だけ
- 外部システム: ES-04（CI/CD パイプライン）
- 前置条件: ログイン済みであること、リリース計画（INF-AD-01）が存在すること、ES-04 と連携していること
- 基本フロー: 1. デプロイ管理画面（SCR-023）にアクセスする → 2.「デプロイを実行」を押す → 3. 環境・バージョン・ロールバック手順を選ぶ → 4. ES-04 にデプロイを依頼する → 5. ES-04 からデプロイ結果を取得する → 6. デプロイ結果（INF-AD-03）を登録する → 7. 完了メッセージを表示する
- 代替フロー 4a: ES-04 に接続できない場合はエラーメッセージを表示し、利用者が再試行する
- 後置条件: デプロイ結果（INF-AD-03）が登録され、EVT-AD-005「デプロイが実行された」が発行される（基本フロー6の完了後）
- 制約1: ES-04 との連携が必要。制約2: ES-04 への接続権限が必要
- BUC-AD-03 制約1: 環境とバージョンは必須。制約2: デプロイの実行は開発者のみ

## 前提

- 仕様: `spec780-task.md`
- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-007 デプロイを実行する.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-03 デプロイ結果_情報属性一覧.md`
- イベント: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.イベント/EVT-AD-005 デプロイが実行された_イベント属性一覧.md`（正本ではない）
- 物理データモデル（`docs/23 詳細設計書/AG_アジルーム/01 データベース設計/`）と `2_RDRASpec` にデプロイ結果の定義はない
- #774〜#779（リリース計画・リリースノート）の決定を引き継ぐ（`docs/plans/issue-774-plan.md`〜`docs/plans/issue-779-plan.md`）

## Tidy First（振る舞いを変えない整理）

1. T1: `ReleasePlanningRoleCheckImpl`（productDiscovery）の「未削除のプロダクトのいずれかのチームが条件を満たすか」の判定を `anyTeamMatches` に取り出した。新しい `isDeveloper` が同じ判定を使う。返す値は変えていない
2. T2: `ReleasePlanningPermissions` の拒否メッセージの組み立てを `denied` に取り出した。新しい `requireDeveloper` が同じ書式を使う。既存のメッセージ（"Only the product owner or a developer of the product can ...: product N"）は変えていない
3. T3: 4 か所（`UpdateReleaseCommandService`・`CreateReleaseNoteCommandService`・`UpdateReleaseNoteCommandService`・`ReleaseNoteQueryService`）で重複していた「リリース計画を取得し、なければ 404 にする」処理を `ReleasePlanLookup.getExisting` にまとめた。例外の型（`EntityNotFoundException`）とメッセージは変えていない。リポジトリのテストダブル（Mockito）でも同じ判定になるよう、リポジトリの default メソッドにせず `findById` を呼ぶ静的メソッドにした

各整理の後に、既存の releaseManagement の small テスト（247 件）・medium テスト（63 件）と `ReleasePlanningRoleCheckImplTest` が通ることを確かめた。

## RDRA 資料間の食い違いと解決

spec780-task.md の優先順位（項目辞書がフィールド長・初期状態の正本、UC 本文が明示する必須性が正本、EVT 属性一覧と画面仕様は正本ではない）で解決した。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| D1 | ステートマシン図と INF-AD-01 は、UC-AD-007 でリリース計画を「準備完了→実施中→完了」へ遷移させている | リリース計画の状態は変えない | UC 本文の後置条件は INF-AD-03 の登録と EVT-AD-005 の発行だけで、INF-AD-01 の使用目的も「関連付ける情報」。#775 の U2・#778 の C2 と同じ判断。現行コードには準備完了へ遷移させる手段もない |
| D2 | リリース計画の状態でデプロイの実行を制限するか | 制限しない | 登録してもリリース計画は変わらない（#777 の N5 と同じ）。前置条件は計画が存在することだけ |
| D3 | 終端状態（成功・ロールバック）への操作の 409 をどこで実現するか | `DeployResult` の遷移メソッドが `IllegalStateException` を投げ、既存のハンドラーで 409 にする | ステートマシン図で Success と Rollback が `<<exit>>`。この UC には既存のデプロイ結果を操作する API がないため、ドメインの単体テストで確かめる |
| D4 | 項目の桁数 | 環境 100、バージョン 100、ロールバック手順 5000、エラーメッセージ 5000 | 項目辞書に桁数の定めがない。環境・バージョンは EVT-AD-005 の制約（最大 100 文字）に合わせた（#774 の D3 と同じ考え方）。長文の 2 項目は #777 の N2 に倣った |
| D5 | 実行者の型（EVT-AD-005 では String 255） | `executed_by BIGINT`（従業員の Snowflake ID） | #774 の D8 と同じ。EVT 属性一覧は正本ではない |
| D6 | 画面 SCR-023 の名前が、UC 本文（デプロイ管理）と UC 複合図で食い違う | 画面は作らない | 画面仕様は正本ではなく、spec の対象は backend |
| D7 | 同一性（環境・バージョン・開始日時が同じなら同じ結果）に一意制約を張るか | 張らない | 開始日時はシステムが Clock から決めるため、利用者の操作で重複しない。登録を拒否すると、実際に行われたデプロイの記録が失われる |
| D8 | ES-04 の API | 汎用の契約を仮定する（`POST /deployments`、本文 `{releasePlanId, environment, version, rollbackProcedure}`、応答 `{status, errorMessage}`、状態は `DeployResultStatus` のコード値） | RDRA に定義がない。sprintExecution の先例（UC-SP-019 の `CiCdPipelineClient`）に倣った。ID は JSON では文字列にする（AGENTS.md） |

## 設計判断

- API は `POST /api/v1/release-plans/{releasePlanId}/deploy-results` とし、201 で登録したデプロイ結果を返す。計画とデプロイ結果は多対1のため、計画の下の複数形のパスにする。本文は `{actorEmployeeId, environment, deployVersion, rollbackProcedure}`。応答の ID は文字列
- 処理の順序は 計画の存在（404）→ 開発者の判定（403）→ 開始日時を Clock から取得 → ES-04 に依頼 → `DeployResult.start`（デプロイ中）→ ES-04 の結果に応じて遷移 → 保存 → EVT-AD-005 の発行。入力の検証（400）はコントローラーで行う
- ES-04 の結果と記録内容: 成功 → 成功、失敗 → 失敗（エラーメッセージを記録）、ロールバック → 失敗を経てロールバック（エラーメッセージを残す）、デプロイ中 → デプロイ中のまま（終了日時なし）。ES-04 の状態をそのまま代入せず、ドメインの遷移規則を通す
- ES-04 を呼ぶ前にデプロイ中の行を保存しない。代替フロー4a では何も登録しないため。ES-04 の失敗は `DeployPipelineException` として捕捉せずに伝え、502（RFC 9457）にする。detail には接続先やトークンを含みうる内部のメッセージを出さず、再試行を促す文言にする。例外は `IllegalArgumentException`・`IllegalStateException` を継承しない（400・409 に変換されないため）
- 開発者の判定は、既存の `isProductOwnerOrDeveloper` が PO を許すため使わず、ポートに `isDeveloper` を追加した。開発者の定義（メンバーで PO でも SM でもない）は既存と同じ
- ES-04 のクライアントは releaseManagement の internal に新しく作る（`DeployPipelineClient`）。sprintExecution の `CiCdPipelineClient` は別モジュールのパッケージプライベートな型で、共通化するとモジュール境界を壊すため。接続先とトークンは同じ ES-04 のため `agiloom.ci-cd.base-url`・`agiloom.ci-cd.access-token` を共用し、タイムアウト（接続5秒・読み取り15秒）も合わせる。Bean のメソッド名は sprintExecution の `ciCdPipelineClient` と重ならない `deployPipelineClient` にする
- ES-04 のエラーメッセージは、空白だけなら未設定にし、記録できる最大文字数（5000）に切り詰める。外部の応答の長さで登録全体を失敗させないため
- 失敗からロールバックへの遷移では、終了日時と更新日時をその時刻にする
- バージョンの項目名は、楽観ロックの `version` 列と区別するため、Java・API・列で `deployVersion`・`deploy_version` にそろえる
- 区分値 `DeployResultStatus`（DEPLOYING・SUCCESS・FAILED・ROLLBACK）は英語のコード値を DB に持ち、日本語ラベルはアプリ側で対応付ける（ADR-003）。最大文字数は `DeployResult` の定数を正とし、検証・列定義・テストはこの定数を参照する（ADR-002）

## 実装内容

- spi: `DeployResult`（Entity）、`DeployResultStatus`、`DeployExecuted`（EVT-AD-005）を追加。`ReleasePlanningRoleCheck` に `isDeveloper` を追加
- internal: `ExecuteDeployCommand`・`ExecuteDeployRequest`・`ExecuteDeployCommandService`・`DeployResultRepository`・`DeployResultQueryService`・`DeployResultCommandController`・`DeployResultResponse`・`DeployPipelineClient`・`DeployPipelineClientConfig`・`DeployPipelineResult`・`DeployPipelineException` を追加（すべてパッケージプライベート）。`ReleasePlanningPermissions` に `requireDeveloper` を追加。`ReleasePlanExceptionHandler` の対象に `DeployResultCommandController` を加え、`DeployPipelineException` を 502 にする
- productDiscovery: `ReleasePlanningRoleCheckImpl` に `isDeveloper` を実装
- Flyway: `backend/src/main/resources/db/migration/ag/V20261215100000__add_deploy_results_table.sql`（`undecided_ag.deploy_results`。releases への FK、状態の CHECK 制約、楽観ロックの version 列。release_plan_id に一意制約は張らない）

## 影響範囲

- releaseManagement モジュール内の追加と、ポートへのメソッドの追加（実装は productDiscovery）。既存のリリース計画・リリースノートの API の振る舞いは変えていない
- 他事業領域の型・テーブルは参照しない。FK は同じスキーマの releases だけに張る
- sprintExecution の ES-04 連携（UC-SP-019）は変えていない。設定値を共用するだけ

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `DeployResultStatusTest` | small | コード値・ラベル |
| `DeployResultTest` | small | 開始（初期状態デプロイ中、必須・桁数・任意項目の正規化）、許す遷移、許さない遷移はどの項目も変えずに拒否、終端状態の判定が引数の検証より先 |
| `DeployPipelineClientTest` | small | ES-04 への依頼の内容、Bearer ヘッダーの有無、結果の変換、エラーメッセージの正規化、失敗の分類、例外メッセージにトークンを含めない |
| `ExecuteDeployCommandServiceTest` | small | 判定の順序、ES-04 の結果ごとの記録内容、開始・終了日時、保存の後に 1 回だけ発行、PO を許さない、ES-04 の失敗で登録も発行もしない、リリース計画を変えない |
| `DeployResultCommandControllerTest` | small | 201・400・404・403・502・409 |
| `DeployResultMigrationTest` | small | マイグレーションスクリプトのバージョン・列・CHECK・FK・一意制約がないこと |
| `ReleasePlanningRoleCheckImplTest`（追記） | small | `isDeveloper` |
| `ExecuteDeployMediumTest` | medium | API から DB の行・イベントの受信・ES-04 のスタブまで。権限・404・400 で何も起きないこと、多対1 |
| `ExecuteDeployPipelineFailureMediumTest` | medium | 到達できない ES-04 に対して 502、登録しない、応答に内部の情報を含めない、再試行しても登録しない |

## 未対応・確認事項

- ES-04 の実際の API（パス、項目、状態コード）は RDRA に定義がない（D8）。実際の製品が決まったら、`DeployPipelineClient` の契約を合わせる
- リリース計画の「準備完了→実施中→完了」の遷移（D1）は、#775 の U2 と合わせて別途判断する
- 画面 SCR-023 と完了メッセージ（基本フロー1・2・7）は作らない（D6）
- デプロイ結果の参照（UC-AD-008）は別の Issue
- EVT-AD-005 の処理フロー2「通知送信」は受信側の UC で扱う
- api-gateway のルーティングは、既存のリリース管理の API と同じく未対応
