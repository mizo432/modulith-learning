# Issue #778 UC-AD-005 リリースノートを更新する 実装計画

## 対象

- UC-AD-005「リリースノートを更新する」（AG-06 成果適応、BUC-AD-02、関連アクター ACT-02 PO・ACT-04 開発者）
- 正本: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-06 成果適応/03.システム境界/01.ユースケース/UC-AD-005 リリースノートを更新する.md`
- 対象モジュール: backend の `undecided.agiloom.releaseManagement`（#774 で新設、#775 で更新、#776 で参照、#777 でリリースノートの作成を追加済み）
- 前提: #777（PR #1260）は作業開始の時点で develop に未マージだったため、同じ内容の差分（`git diff 28f470d99 515a94417`）を作業ツリーに取り込んでから実装した

## UC の要点

- 前置条件: ログイン済みで、リリースノート（INF-AD-02）が存在すること
- 基本フロー: 更新対象のリリースノートを選び、変更内容・既知の問題・アップグレード手順を修正して保存し、INF-AD-02 を更新する
- 代替フロー 4a: 必須項目が未入力ならエラー
- 後置条件: INF-AD-02 が更新され、EVT-AD-004「リリースノートが更新された」が発行される（基本フロー6 の完了後）
- 制約: 変更内容は必須（制約1）、5000 文字以内（制約2）
- BUC-AD-02 制約2: リリースノートの作成・更新は PO と開発者だけ

## Tidy First（振る舞いを変えない整理）

1. T1: リリース計画が存在しない場合の `EntityNotFoundException("Release plan not found: {ID}")` を作る処理を、internal のパッケージプライベートな `NotFoundExceptions.releasePlan` にまとめた。対象は `UpdateReleaseCommandService`・`CreateReleaseNoteCommandService`・`ReleasePlanQueryController` の 3 か所。例外の型とメッセージは変えていない
2. T2: `ReleaseNote.create` の中の変更内容の検証と、既知の問題・アップグレード手順の正規化を、private static メソッド（`validChanges`・`normalizedKnownIssues`・`normalizedUpgradeInstructions`）に切り出した。更新から同じ規則を使うための整理。null の検査の順序、例外の型とメッセージは変えていない
3. T3: `ReleaseNoteCommandController` の「ID でリリースノートを読み直して応答に変換する」処理を private メソッド `responseOf` に切り出した。PUT から同じ処理を使うための整理

テストを先に書いていた（新しいテストが未実装の型を参照し、テストのコンパイルが失敗する）ため、整理の間は新しいテストを一時的に作業ツリーの外へ移し、既存の small テスト（`./gradlew :backend:test --tests 'undecided.agiloom.releaseManagement.*'`、176 件）を T1 の後、T2・T3 の後に実行して、すべて成功することを確かめた。その後、新しいテストを戻してコンパイルが失敗すること（Red）を確かめてから実装した。

## RDRA 資料間の食い違いと解決

spec の優先順位（項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性一覧・画面仕様は正本にしない）で決めた。

| # | 論点 | 採用 | 根拠 |
|---|------|------|------|
| C1 | イベント ID | EVT-AD-004。spec の「EVT-AD-005 相当」は採らない。名前は `ReleaseNoteUpdated` | UC 本文の後置条件・関連イベントは EVT-AD-004。イベント一覧では EVT-AD-005 は「デプロイが実行された」（UC-AD-007）。#777 の N1 と同じ判断 |
| C2 | ドラフトから公開への遷移を UC-AD-005 に含めるか | 含めない。更新では状態を変えない | UC 本文の基本フロー・制約に公開の操作がない。ステートマシン図は遷移のきっかけを UC-AD-005、INF-AD-02 の状態遷移表は UC-AD-004 としていて互いに食い違う。spec は「UC 定義に従う」としている。#777 の計画書の「公開は UC-AD-005 の範囲」という記載は、UC 本文を確かめた結果、採らなかった |
| C3 | 終端状態の扱い | 公開（PUBLISHED）のリリースノートの更新は 409 にし、何も変えない。リリース計画の状態では制限しない | spec「終端状態は完全不変（409）」。ステートマシン図で Published_AD は `<<exit>>`。リリースノートの更新はリリース計画を変更しない（#777 の N5 と同じ考え方） |
| C4 | EVT-AD-004 の属性（属性一覧では releaseNoteId・更新内容・更新者・更新日時） | 「更新内容」を更新後の変更内容・既知の問題・アップグレード手順の 3 項目として持ち、計画 ID・プロダクト ID・リリース名・対象バージョンも含める | EVT 属性一覧は正本ではない。既存の `ReleaseUpdated` と `ReleaseNoteCreated` の構成に合わせた |
| C5 | 画面 SCR-022 と更新完了メッセージ（基本フロー1〜3・7） | 作らない | 画面仕様は正本ではない。UC複合図では SCR-022 が「Sprint Retrospective」で UC 本文と食い違う。#776・#777 と同じく対象は backend |

## 設計判断

| 判断 | 内容 | 理由 |
|------|------|------|
| API | `PUT /api/v1/release-plans/{releasePlanId}/release-note`。200 で更新後のリリースノートを返す | 作成（POST）と同じ、計画と 1 対 1 のリソースを置き換える。`/api/v1/release-notes/{id}` を別に作ると同じリソースの表現が二重になる |
| 置き換えの意味 | 本文で 3 項目すべてを置き換える。任意項目を省略・空白にすると null になり、既存の値は消える | 既存のリリース更新（`UpdateReleaseRequest`）と同じ意味 |
| 判定の順序 | 計画の存在（404）→ 権限（403）→ リリースノートの存在（404）→ 終端状態（409） | 権限のない操作者にリリースノートの有無を明かさない（#777 と同じ方針） |
| 権限 | 保存済みの計画のプロダクトで `ReleasePlanningPermissions.requireProductOwnerOrDeveloper` を判定する（操作名 "update a release note"） | BUC-AD-02 制約2・関連アクター ACT-02・ACT-04。既存のポートで満たせる |
| 部分更新の防止 | `ReleaseNote.update` は 3 項目をすべて検証してから書き換える | 拒否した場合に一部の項目だけ書き換わることを防ぐ |
| 楽観ロック | `saveAndFlush` で検出した `OptimisticLockingFailureException` を `IllegalStateException("Release note was updated by another request")` に変換し 409 にする | 既存ハンドラーのメッセージ（"Release plan was updated by another request"）はリリースノートに合わない。DB・ORM のメッセージは応答に含めない（#777 の一意制約違反の変換と同じ方式） |
| 更新者 | 列を追加せず、イベントの `updatedBy` で運ぶ | INF-AD-02 に更新者の属性がない |
| Flyway | 追加しない | #777 の `V20261214100000__add_release_notes_table.sql` に更新に必要な列（changes・known_issues・upgrade_instructions・updated_at・version）がそろっている |

## 影響範囲

- spi: `ReleaseNote`（`update` と T2）、`ReleaseNoteStatus`（`isTerminal`）、`ReleaseNoteUpdated`（新規、EVT-AD-004）
- internal: `UpdateReleaseNoteCommand`・`UpdateReleaseNoteRequest`・`UpdateReleaseNoteCommandService`・`NotFoundExceptions`（新規）、`ReleaseNoteRepository`（`findByReleasePlanId`）、`ReleaseNoteCommandController`（PUT と T3）、`UpdateReleaseCommandService`・`CreateReleaseNoteCommandService`・`ReleasePlanQueryController`（T1）、`ReleasePlanExceptionHandler`（Javadoc）
- 既存テスト: `ReleaseNoteCommandControllerTest` のコントローラーの生成に、更新サービスのモックを渡すようにした（振る舞いのテストは変えていない）
- 他のモジュールへの新しい依存はない。`ReleaseNoteUpdated` の受信側は現時点でない

## テスト計画

| テスト | 種別 | 確かめること |
|--------|------|--------------|
| `ReleaseNoteStatusTerminalTest` | small | 公開は終端状態、ドラフトは終端状態でない |
| `ReleaseNoteUpdateTest` | small | 3 項目の置き換えと更新日時、変えない項目の維持、任意項目の消去と正規化、最大文字数の境界値、拒否した場合にどの項目も変わらないこと、公開済みの更新の拒否 |
| `UpdateReleaseNoteCommandServiceTest` | small | 判定の順序（404 → 403 → 404 → 409）、保存とイベント発行の順序と値、作成者を上書きしないこと、楽観ロックの失敗の 409 への変換 |
| `UpdateReleaseNoteControllerTest` | small | 200 の応答、コマンドへの受け渡し、入力エラー・数値でない ID・読めない本文の 400、404・403・409 の RFC 9457 応答 |
| `UpdateReleaseNoteMediumTest` | medium | API から DB の行（version の増加を含む）・イベントの受信まで、PO・開発者・SM・チーム外、計画・リリースノートが存在しない場合の 404、公開済みの 409 |

## 未対応・確認事項

- SCR-022 画面（frontend）は作っていない（C5）
- ドラフトから公開への遷移は実装していない（C2）。どの UC で公開するかは RDRA 資料の間で食い違っている
- api-gateway は `/api/v1/**` を通していない（既存のリリース API すべてに共通、#776 の計画書に記録済み）
- #777（PR #1260）が先にマージされた後、このブランチを develop に合わせる必要がある
