# Issue #1129 計画: UC-BL-023 第3段 Story Map 変更履歴（INF-BL-21）

## 目的と範囲

- Story Map 変更履歴（INF-BL-21）の記録：変更タイプ（CREATE／UPDATE／DELETE／REORDER／VERSION）、対象エンティティ、変更者、変更日時
- 変更履歴の参照 API と SCR-007 の USM-06（詳細・編集パネル）での履歴表示
- UC-BL-023 基本フロー10 と業務ルール BR-USM-12 の実現
- VERSION は列挙値のみ定義し、記録は第4段（#1127 バージョン管理）の範囲とする
- ベースは PR #1159（#1126）のブランチ modulith-learning-1126（積み重ね PR。#1159 マージ後に develop へ付け替える）

## 設計

- spi に StoryMapChangeHistory エンティティと StoryMapChangeType（label 付き）・StoryMapChangeTarget（label 付き）を追加する。テーブル story_map_change_histories（schema undecided_ag）
- internal の StoryMapHistoryRecorder が記録を担い、7つのコマンドサービス（Map／Activity／Task／Story 配置／Persona／Release Slice／Slice 割り当て）の全変更操作から呼ぶ
- changeContent は「Activity「探す」を作成」のような人が読める要約文とする（最大2000文字）
- マップ削除時は履歴もカスケード削除する（第1段・第2段の集約削除と一貫させる）。マップ自体の DELETE は記録しない
- 参照は StoryMapQueryService.getChangeHistories（requireViewer、新しい順）→ GET /story-maps/{storyMapId}/change-histories
- フロントエンドは「変更履歴」ボタンからダイアログ（USM-06）で一覧表示する

## Tidy First

- 実装前に既存コードで必要な整理があれば最小限行う

## テスト計画

- Small: StoryMapHistoryRecorder の単体テスト、QueryService の履歴取得テスト、各コマンドサービスの既存テストへ recorder のモック追加
- Medium: StoryMapChangeHistoryMediumTest（操作→履歴の記録内容・並び順・権限を検証）
- フロントエンド: StoryMapBoard の履歴ダイアログ表示テスト

## 結果

- バックエンド: StoryMapChangeHistory（INF-BL-21）と StoryMapChangeType／StoryMapChangeTarget を追加し、全7コマンドサービスの変更操作から StoryMapHistoryRecorder で履歴を記録するようにした。参照 API（GET /story-maps/{storyMapId}/change-histories、参照権限・新しい順）と Flyway マイグレーション V20261204190000 を追加。マップ削除時は履歴もカスケード削除する
- フロントエンド: SCR-007 に「変更履歴」ボタンと履歴ダイアログ（USM-06）を追加
- 検証（実測）: バックエンド Small 2765件・失敗0・スキップ1／Medium は StoryMap 系 10件・失敗0（うち変更履歴3件）／フロントエンド 37スイート 384件（383成功・1スキップ）、npmBuild 成功
- 所要時間: 約1時間50分（見込み約2時間30分）
- PR は #1159（#1126）のブランチをベースにした積み重ね PR とする
