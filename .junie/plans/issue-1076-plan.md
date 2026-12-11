# Issue #1076 UC-SP-019 ビルド・デプロイ状況を確認する 実装計画

## 対象

- UC-SP-019「ビルド・デプロイ状況を確認する」（RDRA: AG-04 スプリント実行、BUC-SP-02、ACT-04 開発者、優先度 高）
- 開発者が Sprint Backlog 項目を 1 件指定すると、ES-04（CI/CD パイプライン）からビルドとデプロイの状況を取得して返す
- 代替フロー 4a: ES-04 に接続できない場合はエラーを返し、利用者が再試行できる
- 制約: ES-04 との連携、ES-04 への接続権限
- 対象モジュール: `undecided.agiloom.sprintExecution`（バックエンドのみ）。spec の規約により参照系（クエリ側）として実装する

## 前提

- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-04 スプリント実行/03.システム境界/01.ユースケース/UC-SP-019 ビルド・デプロイ状況を確認する.md`
- 項目辞書（`2_RDRASpec/項目辞書.md`）と物理データモデル（`2_RDRASpec/物理データモデル.md`）に build・deploy の定義はない
- INF-SP-03（`sprint_backlog_items`）にビルド・デプロイの列はない。今回は DB を変更しない
- ES-04 は AG-04 の外部システム一覧に定義されていない（ES-AG-01 のみ）

## RDRA 資料間・spec との食い違いと解決

spec の優先順位: 項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様（フィールドの正本にしない）。spec の規約（参照系）は RDRA より優先する。

| # | 論点 | 資料ごとの記述 | 採用 | 根拠 |
|---|------|----------------|------|------|
| 1 | 基本フロー 5（INF-SP-03 の更新）と EVT-SP-015 の発行 | UC 本文は更新と発行を求める。spec は「参照系、クエリ側に実装」 | 保存も発行もせず、ES-04 から取得した状況を応答で返す | spec の規約が上位。EVT-SP-015 のトリガーは CI/CD フック受信で利用者操作ではない。UC 複合図 §7 も INF-SP-03 を「参照」としている |
| 2 | 状況の値 | EVT 概要は 成功・失敗。EVT 属性一覧・SCR 属性一覧は 成功・失敗・実行中。上位資料に定義なし | `SUCCESS`／`FAILURE`／`RUNNING` の 3 値をビルド・デプロイで共通に使う | 上位資料に定義がないため値の多い下位資料を採る。コード値は英語（ADR-003） |
| 3 | デプロイ状況の必須性 | EVT で任意 | 任意（なければ null） | 上位資料と矛盾しない |
| 4 | URL の最大長 1000 | EVT のみ | 検証しない | 保存しないため制約を置く場所がない |
| 5 | ES-04 の正体と API | RDRA に定義なし | 汎用の HTTP 契約を仮定し、接続先を設定で変えられるようにする | 確認事項に記録 |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `GET /api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/build-deploy-status`、200 で `sprintId`・`sprintBacklogItemId`（文字列）、`buildStatus`、`buildUrl`、`deployStatus`、`deployUrl` | 既存の `/backlog-items/{id}/status` などとパスの形を揃える。ID は文字列（AGENTS.md） |
| 区分値 | spi に `PipelineStatus { SUCCESS, FAILURE, RUNNING }` | ADR-003。`spi/TaskStatus` に倣う |
| 判定順 | ID 変換（400）→ スプリントの存在（404）→ スプリント内の項目の存在（404、論理削除済み・別スプリントを含む）→ ES-04 の呼び出し | 存在しない対象では外部システムを呼ばない |
| ES-04 の失敗 | 非 2xx・通信失敗・不正な応答（buildStatus なし、定義外の値、本文なし）はすべて `CiCdPipelineException`（`RuntimeException` 継承）にし、`SprintBoardExceptionHandler` で 502 と Problem Details を返す。detail は利用者向けの固定文言にする。サーバー側では再試行しない | 代替フロー 4a。#1131（ES-03 の失敗は 502）と同じ |
| ES-04 の契約（仮） | `GET {agiloom.ci-cd.base-url}/sprint-backlog-items/{id}/build-deploy-status` → `{buildStatus, buildUrl, deployStatus, deployUrl}`。`agiloom.ci-cd.access-token` が空でなければ `Authorization: Bearer` を付ける。タイムアウトは接続 5 秒・読み取り 15 秒 | `GitHubApiConfig` と同じ形。トークンは UC 制約 2 |
| 配置 | `internal/query`: `CiCdPipelineClient`・`CiCdPipelineClientConfig`（package-private）、`BuildDeployStatus`（record）・`CiCdPipelineException`・`BuildDeployStatusQueryService`（public）。`internal/presentation`: `BuildDeployStatusQueryController`・`BuildDeployStatusResponse` | 既存の query・presentation の分け方に合わせる |
| 時刻 | Clock は使わない | 日時を作らない |
| 権限 | アプリでは判定しない | API Gateway に寄せる方針（#1072 と同じ） |

## Tidy First（振る舞いを変えない整理、3 件）

1. presentation の ID 変換を `Ids.of` に集約: `SprintBacklogItemQueryController`・`SprintProgressQueryController`・`IncrementConfirmationCommandController`（private `idOf`）の `SnowflakeId.of(Long.parseLong(...))` を置き換える。`NumberFormatException` が 400 になる点は変わらない
2. query のスプリント存在確認を集約: `SprintBacklogItemQueryService`・`SprintGoalQueryService`・`SprintProgressQueryService`・`ImpedimentQueryService` の「未削除のスプリントを取得し、なければ `EntityNotFoundException("Sprint not found: " + id)`」を、package-private な `internal/query/Sprints.requireNotDeleted` にまとめる。`SprintCapacityQueryService` は `IllegalArgumentException` を投げる別の契約なので対象外。新しいサービスも使う
3. `spi/SprintBacklogItem` のメソッド部分のインデント（4 スペース）をフィールドと同じ 2 スペースに揃える

各件の後に既存テストが通ることを確かめる。

## 作業順の記録

- ワークフロー（takt development-core）では write_tests ステップがプロダクションコードを編集できないため、テスト（Red）を write_tests ステップで先に書き、Tidy 3 件は implement ステップの冒頭で新しい振る舞いの実装より先に行う。新しいテストは Tidy の対象（`Ids`・`Sprints`）に依存しない

## テストリスト

| テスト | 種別 | 確認すること |
|--------|------|--------------|
| `internal/query/CiCdPipelineClientTest` | small | ES-04 の URL、応答の変換（deploy なしを含む）、トークンあり・なし・空白でのヘッダー、500・404・接続失敗・buildStatus なし・定義外の値・本文なしで `CiCdPipelineException`、例外メッセージにトークンを含めない |
| `internal/query/BuildDeployStatusQueryServiceTest` | small | 正常時に client の結果を返す。スプリント不在・論理削除、項目不在・論理削除・別スプリントで 404 になり client を呼ばない。client の例外をそのまま伝える |
| `internal/presentation/BuildDeployStatusQueryControllerTest` | small | 200 の JSON（文字列 ID、deploy なし）、404・400（2 種）・502 の Problem Details、502 の detail に内部メッセージを含めない |
| `internal/query/CheckBuildDeployStatusMediumTest` | medium | 実 DB で正常系・別スプリント・論理削除。実行前後で項目の version・updated_at が同じでアクティビティが増えない。実際の Bean 配線と `agiloom.ci-cd.base-url` で接続失敗が `CiCdPipelineException` になる |

## スコープ外

| 項目 | 理由 |
|------|------|
| INF-SP-03 への保存と EVT-SP-015 の発行（CI/CD フック受信） | spec の「参照系」。EVT のトリガーは外部からのフックで、別のユースケース |
| フロントエンド（SCR-015） | spec の対象はバックエンドの sprintExecution |
| 権限の判定 | API Gateway に寄せる方針 |
| アクティビティの記録 | EVT-SP-015 の処理フローに属する |

## 確認事項（作業は止めずに続行）

- ES-04 の正体（製品と API）が RDRA に定義されていない。ES-04 の契約と既定 URL（`http://localhost:8090`）は仮で、実際の CI/CD に合わせて `CiCdPipelineClient` を差し替える前提
- UC 基本フロー 5 と EVT-SP-015 は spec の参照系の指示を優先して実装しない。CI/CD フックを受信するユースケースを別に作るかは利用者が判断する
- ag マイグレーションに同じバージョン番号のファイルがある（V20261115130000、V20261209170000、V20261210100000）。今回は DB を変えないので対応しない
