# Issue #775 UC-AD-002 リリースを更新する 実装計画

## 対象

- UC-AD-002「リリースを更新する」（RDRA: AG-06 成果適応の AD 系、アクター ACT-02 PO・ACT-04 開発チーム）
- 既存のリリース計画（INF-AD-01）のリリース対象（リリース名・対象バージョン）・計画日付・依存関係を修正して保存する
- 前置条件: リリース計画が存在すること
- 後置条件: リリース計画が更新され、EVT-AD-002「リリースが更新された」を発行する

## 前提

- 仕様: `spec775-task.md`
- UC 定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-002 リリースを更新する.md`
- 項目辞書（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/04.システム/03.情報属性/INF-AD-01 リリース計画_情報属性一覧.md`
- 物理モデル: `docs/23 詳細設計書/AG_アジルーム/01 データベース設計/02 テーブルカラム定義/index.md`（23. releases）
- 補助資料（正本ではない）: EVT-AD-002 の属性一覧、ステートマシン図（Release Plan）
- #774 の決定 D1〜D11（`docs/plans/issue-774-plan.md`）を引き継ぐ

## Tidy First（振る舞いを変えない整理）

1. `ReleasePlan.plan` の中のリリース名・対象バージョンの検証を `requireReleaseTarget`、依存関係の正規化（空白だけなら null）と最大文字数の検証を `normalizeDependencies` に取り出した。例外の型とメッセージは変えていない
2. `ReleasePlanningRoleCheck`・`ReleasePlanPermissionDeniedException` の Javadoc を、計画と更新の両方を指す文言にした

整理の後、変更前の releaseManagement の small テスト（65 件）を実行し、すべて成功した。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| U1 | 更新できる項目 | リリース名・対象バージョン・計画日付・依存関係 | spec「更新可能項目は UC のとおりリリース対象・日付・依存関係」。リリース対象はリリース名と対象バージョン（#774 D3・D4 の解釈） |
| U2 | 状態の遷移 | 更新では状態を変えない | ステートマシン図と INF-AD-01 の状態遷移表は UC-AD-002 を「計画中→準備中→準備完了」の契機にしているが、spec の更新可能項目に状態が含まれない。状態遷移を UC-AD-002 に含めるかは確認事項 |
| U3 | EVT-AD-002 の「更新内容」 | 更新後の値（リリース名・対象バージョン・計画日付・依存関係）を個別の属性で持つ。productId も持つ | EVT 属性一覧は正本ではない。`ReleasePlanned` と同じ形にし、購読側が対象を特定できるようにする（#774 と同じ判断） |
| U4 | 依存関係の保存先 | 既存の `releases.dependencies` 列。Flyway は追加しない | spec「依存関係の保持にテーブル追加が必要なら」。INF-AD-01 では String の 1 項目で、既存の列に保存できる |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `PUT /api/v1/release-plans/{releasePlanId}`、本文 `{"actorEmployeeId","name","targetVersion","plannedDate","dependencies"}`。全項目を置き換え、200 と `ReleasePlanResponse` を返す | 更新項目を UC がすべて挙げているため全置換にした。PUT で 200 と本文を返すのは既存の更新 API と同じ。照会 API と同じリソースのパス |
| 依存関係の省略 | 省略・空白だけなら null にし、既存の値は消える | 全置換のため。空白の扱いは計画時と同じ（項目辞書 1.3） |
| 判定順 | Bean Validation（400）→ 計画の取得（404）→ 権限（403）→ 重複（409）→ 更新・保存 → イベント発行 | 権限の判定に計画のプロダクトが要る。権限のない人に重複の有無を明かさない |
| 権限 | 保存済みの計画のプロダクトについて、PO または開発者だけ（`ReleasePlanningRoleCheck` を再利用）。SM・チーム外は 403 | spec「権限は ACT-02／ACT-04」 |
| 重複 | 同じプロダクトの自分以外の計画とリリース名・対象バージョンが重なれば 409。日付だけを変える更新は重複にしない | INF-AD-01 の同一性・単一性（#774 D9） |
| 同時更新 | `@Version` による楽観ロックの失敗と、一意制約違反を 409 にする。DB・ORM のメッセージは応答に含めない | 既存の更新 API と同じ。本文に version は持たない |
| イベント | `ReleaseUpdated(releasePlanId, productId, name, targetVersion, plannedDate, dependencies, updatedBy, updatedAt)` を保存の後に 1 回だけ発行する。拒否したときは発行しない。値が変わらない保存でも発行する | UC 後置条件。UC は値の変化の有無で分けていない |
| 状態による更新の制限 | 設けない | 要求ソースに規定がない。現時点ではすべての計画が PLANNED |
| 日時 | 更新日時は `Clock` から取る | spec 制約 |

## 実装内容

- spi: `ReleasePlan#update`（新規メソッド）、`ReleaseUpdated`（新規）、`ReleasePlanningRoleCheck`（Javadoc）
- internal: `UpdateReleaseCommand`・`UpdateReleaseRequest`・`UpdateReleaseCommandService`（新規）、`ReleasePlanCommandController`（PUT を追加）、`ReleasePlanRepository`（`existsByProductIdAndNameAndTargetVersionAndIdNot`）、`ReleasePlanExceptionHandler`（楽観ロックの失敗を 409）、`ReleasePlanPermissionDeniedException`（Javadoc）

## 未対応・確認事項

- SCR-022 画面と更新完了メッセージ（基本フロー1〜3・7）は実装していない（spec の実装内容は backend だけ）
- EVT-AD-002 の処理フロー2「関係者への通知」（イベントの購読）は実装していない
- U2: 状態遷移（計画中→準備中→準備完了）を UC-AD-002 に含めるかは別途判断が必要
- 完了などの状態にある計画を更新できるかどうかは要求ソースに規定がない

## テスト（アサーションは AssertJ、日時は Clock）

- small: `ReleasePlanTest`（`Update`: 項目の置き換え、変えない項目、依存関係の正規化、必須、最大文字数の境界値）、`UpdateReleaseCommandServiceTest`（保存、判定順、保存後のイベント発行、拒否時に保存も発行もしない）、`ReleasePlanCommandControllerTest`（PUT の 200・400・404・403・409）
- medium: `UpdateReleaseMediumTest`（実際の Product・ScrumTeam、DB の列値と version、EVT-AD-002 の受信、開発者は 200、SM・チーム外は 403、存在しない計画は 404、別の計画との重複は 409、日付だけの更新・別プロダクトとの重なりは 200、依存関係の消去）
