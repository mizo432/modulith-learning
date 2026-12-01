# Issue #824 計画：UC-BL-020 変更履歴を参照する

## ユースケースの要点
- 前置条件：ログイン済み、バックログ項目が存在する
- フロー：SCR-011（User Story詳細）で項目を開く → 「変更履歴」を表示 → 変更履歴（と ES-03 のコミット・ブランチ・PR）を確認する
- 制約：参照権限を持つこと、ES-03（ソース管理システム）連携
- 関連情報：INF-BL-01 バックログ項目、INF-BL-08 項目とテスト。イベントなし

## 現状
- 変更履歴を永続化する仕組みは無い。ステータス変更履歴（INF-BL-29）は情報定義のみ
- 変更イベントは2種ある：BacklogItemStatusChanged（状態遷移・見積り・分割で発行）、BacklogItemSprintAssignmentChanged（割当・変更・解除で発行）
- Issue #572 の決定では「履歴は Spring Modulith の JDBC イベント発行ログで担保し、専用の監査ログは持たない」とされている。しかし BacklogItemStatusChanged にはリスナーが1つも無く、リスナーの無いイベントは JDBC ログに行が作られないため、ステータス変更履歴は現状どこにも残らない（スプリント割当は通知モジュールのリスナーがあるため残る）。#572 の前提がステータス変更では成り立っていない

## 設計判断
1. **履歴テーブル方式**（2026-12-01、ユーザー決定）：requirementBacklog 内にリスナーを置き、2つの変更イベントを専用テーブルへ記録して参照する。#572 の意図（履歴を担保する）は保ち、文言（JDBCログで担保）は前提が崩れているため改める。2イベントの javadoc も実態に合わせて更新する
2. 履歴は追記専用とする（更新・削除なし。@Version は持たない）
3. 参照に権限チェックは設けない（ログイン済みユーザーが参照可能。他の参照系 API と同じ。UC の制約1はログインを指す）
4. 項目の存在チェックは行わない（履歴が無ければ空リスト。受入条件の参照 #821 と同じ）
5. ES-03 のコミット・ブランチ・PR 表示は UC-BL-025「ソース管理情報を表示する」（#828）の範囲とし、本 Issue では扱わない（PR 本文に明記する）
6. UC の「変更履歴タブ」は、詳細画面の既存セクション方式に合わせてセクションで実装する（PR 本文に明記する）

## 実装内容
### Backend
- spi `BacklogItemChangeType`：STATUS_CHANGE（ステータス変更）／SPRINT_ASSIGNMENT（スプリント割当）、label() を持つ
- spi `BacklogItemChangeHistory`（テーブル undecided_ag.backlog_item_change_histories）：id、backlogItemId、changeType、fromStatus、toStatus、previousSprintId、sprintId、actorEmployeeId、occurredAt
- internal `BacklogItemChangeHistoryEventListener`（@Component、@ApplicationModuleListener）：2イベントを受けて履歴を保存。ID は SnowflakeIdGenerator
- internal `BacklogItemChangeHistoryRepository`：項目IDで検索し occurredAt 降順・id 降順
- internal `BacklogItemChangeHistoryQueryService`：項目IDで履歴を返す
- internal `BacklogItemChangeHistoryResponse`：record、from(entity) で変換
- BacklogItemQueryController に GET /api/v1/backlog-items/{backlogItemId}/change-history を追加
- Flyway V20261201214500：テーブル作成
- BacklogItemStatusChanged／BacklogItemSprintAssignmentChanged の javadoc を実態へ更新

### Tidy First（実装前）
- BacklogItemQueryController の `SnowflakeId.of(Long.parseLong(...))` の重複（10箇所以上）を private static ヘルパーへ抽出する

### Frontend
- backlogItemService に getChangeHistory と型 BacklogItemChangeHistoryEntry を追加
- ChangeHistorySection：マウント時に履歴を取得（Promise.resolve().then 経由で呼ぶ。#821 の教訓）し、新しい順に「日時・種別・内容・実施者ID」を表示。履歴が無ければ「変更履歴はありません。」
- 詳細画面の RefinementSection の後ろへ組み込む

## テストリスト
### Backend small
- ステータス変更イベントが発行されたとき、STATUS_CHANGE の履歴が変更前後の状態・実施者・日時とともに記録される
- スプリント割当変更イベントが発行されたとき、SPRINT_ASSIGNMENT の履歴が変更前後のスプリントIDとともに記録される
- スプリント割当が解除されたとき、変更後のスプリントIDは null で記録される
- 変更履歴を参照したとき、対象項目の履歴が返る
- 履歴がない項目を参照したとき、空のリストが返る
### Backend medium
- ステータス変更とスプリント割当変更を行ったとき、変更履歴に2件が永続化され新しい順に参照できる
### Frontend
- 変更履歴があるとき、一覧が表示される
- 変更履歴がないとき、その旨が表示される
- ステータス変更のとき、変更前後のステータスが表示される
- スプリント割当のとき、変更前後のスプリントが表示される（未割当を含む）
